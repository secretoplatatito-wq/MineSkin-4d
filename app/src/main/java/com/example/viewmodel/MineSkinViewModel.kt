package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.audio.SoundCue
import com.example.audio.SoundEngine
import com.example.data.MineSkinDatabase
import com.example.data.PreferencesRepository
import com.example.data.ProjectMetaEntity
import com.example.data.ProjectRepository
import com.example.data.UserPreferences
import com.mineskin4d.core.compatibility.CompatibilityEngine
import com.mineskin4d.core.exporter.BedrockPackExporter
import com.mineskin4d.core.geometry.BedrockConverter
import com.mineskin4d.core.importer.BedrockGeometryImporter
import com.mineskin4d.core.importer.BlockbenchImporter
import com.mineskin4d.core.importer.ExternalResourceResolver
import com.mineskin4d.core.importer.GlbGltfImporter
import com.mineskin4d.core.importer.ImageBytesDecoder
import com.mineskin4d.core.importer.ObjMtlImporter
import com.mineskin4d.core.importer.StarterTemplates
import com.mineskin4d.core.importer.ZipArchiveImporter
import com.mineskin4d.core.importer.ZipImportResult
import com.mineskin4d.core.model.AnimationMode
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.BedrockTestReport
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.BoneAnimationTrack
import com.mineskin4d.core.model.BoneKeyframe
import com.mineskin4d.core.model.CompatibilityAssessment
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.CustomAnimationClip
import com.mineskin4d.core.model.ExportFileEntry
import com.mineskin4d.core.model.ExportPackage
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.MeshPart
import com.mineskin4d.core.model.MinecraftDefaultAnimation
import com.mineskin4d.core.model.MinecraftPlatform
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.ParticleAttachment
import com.mineskin4d.core.model.ParticlePreset
import com.mineskin4d.core.model.ProfilePreset
import com.mineskin4d.core.model.ProjectStatus
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.ValidationIssue
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.scene.SceneNormalizer
import com.mineskin4d.core.scene.UndoRedoHistory
import com.mineskin4d.core.segmentation.CutPlane
import com.mineskin4d.core.segmentation.CutPreviewResult
import com.mineskin4d.core.segmentation.MeshSegmenter
import com.mineskin4d.core.texture.DecodedImage
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.texture.TextureAtlasBaker
import com.mineskin4d.core.validation.PackageValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class EditorTab(val label: String) {
  OUTLINER("Outliner"),
  SEGMENT("Segment"),
  RIG("Rig"),
  ANIM("Anim"),
  PARTICLES("Particles"),
  TEXTURE("Texture"),
  CONVERT("Convert"),
}

data class ActiveTaskProgress(
  val title: String,
  val stage: String,
  val progress: Float,
)

class MineSkinViewModel(application: Application) : AndroidViewModel(application) {
  private val db = MineSkinDatabase.get(application)
  private val projectRepo = ProjectRepository(application, db)
  private val prefsRepo = PreferencesRepository(application)
  val soundEngine = SoundEngine()

  val preferences: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = UserPreferences(),
  )

  val projects: StateFlow<List<ProjectMetaEntity>> = projectRepo.observeProjects().stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = emptyList(),
  )

  val testReports: StateFlow<List<BedrockTestReport>> = projectRepo.observeTestReports().stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = emptyList(),
  )

  private val _currentProject = MutableStateFlow<SkinProject?>(null)
  val currentProject: StateFlow<SkinProject?> = _currentProject.asStateFlow()

  private val _convertedPreviewModel = MutableStateFlow<ModelAsset?>(null)
  val convertedPreviewModel: StateFlow<ModelAsset?> = _convertedPreviewModel.asStateFlow()

  private val _showConvertedInViewport = MutableStateFlow(false)
  val showConvertedInViewport: StateFlow<Boolean> = _showConvertedInViewport.asStateFlow()

  private val _selectedPartId = MutableStateFlow<String?>(null)
  val selectedPartId: StateFlow<String?> = _selectedPartId.asStateFlow()

  private val _selectedTriangles = MutableStateFlow<Set<Int>>(emptySet())
  val selectedTriangles: StateFlow<Set<Int>> = _selectedTriangles.asStateFlow()

  private val _cutPlanePreview = MutableStateFlow<CutPlane?>(null)
  val cutPlanePreview: StateFlow<CutPlane?> = _cutPlanePreview.asStateFlow()

  private val _cutPreviewResult = MutableStateFlow<CutPreviewResult?>(null)
  val cutPreviewResult: StateFlow<CutPreviewResult?> = _cutPreviewResult.asStateFlow()

  private val _activeEditorTab = MutableStateFlow(EditorTab.OUTLINER)
  val activeEditorTab: StateFlow<EditorTab> = _activeEditorTab.asStateFlow()

  private val _activeTask = MutableStateFlow<ActiveTaskProgress?>(null)
  val activeTask: StateFlow<ActiveTaskProgress?> = _activeTask.asStateFlow()

  private val _importDiagnosticProject = MutableStateFlow<SkinProject?>(null)
  val importDiagnosticProject: StateFlow<SkinProject?> = _importDiagnosticProject.asStateFlow()

  private val _exportRoute = MutableStateFlow(ExportRoute.STANDARD_SKIN_PACK)
  val exportRoute: StateFlow<ExportRoute> = _exportRoute.asStateFlow()

  private val _exportPackage = MutableStateFlow<ExportPackage?>(null)
  val exportPackage: StateFlow<ExportPackage?> = _exportPackage.asStateFlow()

  private val _validationIssues = MutableStateFlow<List<ValidationIssue>>(emptyList())
  val validationIssues: StateFlow<List<ValidationIssue>> = _validationIssues.asStateFlow()

  private val _bannerMessage = MutableStateFlow<String?>(null)
  val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

  private val _canUndo = MutableStateFlow(false)
  val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

  private val _canRedo = MutableStateFlow(false)
  val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

  private val _previewStandardSkin64 = MutableStateFlow<TextureAsset?>(null)
  val previewStandardSkin64: StateFlow<TextureAsset?> = _previewStandardSkin64.asStateFlow()

  private val history = UndoRedoHistory<ModelAsset>(24)
  private var activeJob: Job? = null

  private val androidImageDecoder = ImageBytesDecoder { bytes, _ ->
    runCatching {
      val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
      val w = bmp.width
      val h = bmp.height
      val pixels = IntArray(w * h)
      bmp.getPixels(pixels, 0, w, 0, 0, w, h)
      bmp.recycle()
      DecodedImage(w, h, pixels, pixels.any { ((it ushr 24) and 0xFF) < 255 })
    }.getOrNull()
  }

  fun completeOnboarding() {
    viewModelScope.launch {
      prefsRepo.update { it.copy(onboardingCompleted = true) }
    }
  }

  fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    viewModelScope.launch { prefsRepo.update(transform) }
  }

  fun clearBanner() {
    _bannerMessage.value = null
  }

  fun setEditorTab(tab: EditorTab) {
    _activeEditorTab.value = tab
  }

  fun setShowConvertedInViewport(show: Boolean) {
    _showConvertedInViewport.value = show
  }

  fun cancelActiveTask() {
    activeJob?.cancel()
    activeJob = null
    _activeTask.value = null
    _bannerMessage.value = "Operation cancelled."
  }

  fun createStarterProject(rigged: Boolean) {
    viewModelScope.launch(Dispatchers.Default) {
      val model = if (rigged) {
        StarterTemplates.createIronSentinelRigged()
      } else {
        StarterTemplates.createSingleMeshMascot()
      }
      val now = System.currentTimeMillis()
      val proj = SkinProject(
        id = UUID.randomUUID().toString(),
        name = if (rigged) "Iron Sentinel" else "Mascot Practice Split",
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
        status = if (rigged) ProjectStatus.RIGGED else ProjectStatus.DRAFT,
        model = model,
        conversionProfile = ConversionProfile.forPreset(preferences.value.defaultPreset),
      )
      projectRepo.saveProject(proj)
      openLoadedProject(proj)
      soundEngine.play(SoundCue.IMPORT_COMPLETE, preferences.value)
    }
  }

  fun openProject(projectId: String, onLoaded: () -> Unit) {
    viewModelScope.launch {
      val proj = projectRepo.loadProject(projectId)
      if (proj == null) {
        _bannerMessage.value = "Failed to load project from local storage."
        soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
        return@launch
      }
      openLoadedProject(proj)
      onLoaded()
    }
  }

  private fun openLoadedProject(proj: SkinProject) {
    history.clear()
    _canUndo.value = false
    _canRedo.value = false
    _currentProject.value = proj
    _selectedPartId.value = proj.model.parts.firstOrNull()?.id
    _selectedTriangles.value = emptySet()
    _cutPlanePreview.value = null
    _cutPreviewResult.value = null
    _showConvertedInViewport.value = false
    _convertedPreviewModel.value = proj.convertedGeometry?.let { geo ->
      proj.bakedAtlasTexture?.let { tex -> BedrockConverter.bedrockGeometryToPreviewModel(geo, tex) }
    }
    _previewStandardSkin64.value = TextureAtlasBaker.bakeStandardSkin64x64(proj.model, proj.slimModel)
  }

  fun renameProject(projectId: String, newName: String) {
    val clean = newName.trim().ifBlank { return }
    viewModelScope.launch {
      val proj = projectRepo.loadProject(projectId) ?: return@launch
      val updated = proj.copy(name = clean, updatedAtEpochMs = System.currentTimeMillis())
      projectRepo.saveProject(updated)
      if (_currentProject.value?.id == projectId) _currentProject.value = updated
    }
  }

  fun duplicateProject(projectId: String) {
    viewModelScope.launch {
      val proj = projectRepo.loadProject(projectId) ?: return@launch
      val now = System.currentTimeMillis()
      val dup = proj.copy(
        id = UUID.randomUUID().toString(),
        name = "${proj.name} Copy",
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      )
      projectRepo.saveProject(dup)
    }
  }

  fun toggleArchiveProject(projectId: String) {
    viewModelScope.launch {
      val proj = projectRepo.loadProject(projectId) ?: return@launch
      val updated = proj.copy(archived = !proj.archived, updatedAtEpochMs = System.currentTimeMillis())
      projectRepo.saveProject(updated)
    }
  }

  fun deleteProject(projectId: String) {
    viewModelScope.launch {
      projectRepo.deleteProject(projectId)
      if (_currentProject.value?.id == projectId) {
        _currentProject.value = null
      }
    }
  }

  fun importFromUris(uris: List<Uri>, onReady: () -> Unit) {
    if (uris.isEmpty()) return
    activeJob?.cancel()
    activeJob = viewModelScope.launch {
      try {
        _activeTask.value = ActiveTaskProgress("Importing 3D Assets", "Reading selected files via Android SAF...", 0.2f)
        val ctx = getApplication<Application>()
        val loadedFiles = withContext(Dispatchers.IO) {
          uris.mapNotNull { uri ->
            val name = queryDisplayName(ctx, uri) ?: return@mapNotNull null
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@mapNotNull null
            name to bytes
          }
        }
        if (loadedFiles.isEmpty()) {
          _bannerMessage.value = "No readable files were selected."
          _activeTask.value = null
          return@launch
        }

        val primary = loadedFiles.firstOrNull { (name, _) ->
          val low = name.lowercase()
          low.endsWith(".zip") || low.endsWith(".mcpack") ||
            low.endsWith(".glb") || low.endsWith(".gltf") ||
            low.endsWith(".obj") || low.endsWith(".bbmodel") || low.endsWith(".json")
        } ?: loadedFiles.first()

        val resolver = ExternalResourceResolver { relUri ->
          val clean = relUri.substringAfterLast('/').substringAfterLast('\\')
          loadedFiles.firstOrNull { it.first.equals(relUri, ignoreCase = true) || it.first.equals(clean, ignoreCase = true) }?.second
        }

        val companionImageFiles = loadedFiles.filter { (name, _) ->
          val low = name.lowercase()
          low.endsWith(".png") || low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".webp")
        }

        _activeTask.value = ActiveTaskProgress("Importing 3D Assets", "Parsing ${primary.first}...", 0.55f)
        val now = System.currentTimeMillis()
        var preservedSourceMap: Map<String, ByteArray> = loadedFiles.toMap()

        val project = withContext(Dispatchers.Default) {
          val low = primary.first.lowercase()
          when {
            low.endsWith(".zip") || low.endsWith(".mcpack") -> {
              when (val res = ZipArchiveImporter.importBytes(primary.first, primary.second, androidImageDecoder)) {
                is ZipImportResult.RestoredProject -> {
                  preservedSourceMap = res.extractedFiles
                  res.project.copy(
                    id = UUID.randomUUID().toString(),
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                  )
                }
                is ZipImportResult.ImportedModel -> {
                  preservedSourceMap = res.extractedFiles
                  val norm = SceneNormalizer.normalizeToPlayerScale(res.model)
                  SkinProject(
                    id = UUID.randomUUID().toString(),
                    name = norm.name.ifBlank { "Imported Archive" },
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    status = if (norm.bones.isNotEmpty()) ProjectStatus.RIGGED else ProjectStatus.DRAFT,
                    model = norm,
                    conversionProfile = ConversionProfile.forPreset(preferences.value.defaultPreset),
                    animationMode = if (res.extractedAnimations.isNotEmpty()) AnimationMode.CUSTOM else AnimationMode.MINECRAFT_DEFAULT,
                    customAnimations = res.extractedAnimations,
                    activeCustomAnimationId = res.extractedAnimations.firstOrNull()?.id,
                  )
                }
              }
            }
            low.endsWith(".glb") || low.endsWith(".gltf") -> {
              val glbRes = GlbGltfImporter.importBytesWithAnimations(primary.first, primary.second, resolver, androidImageDecoder)
              val norm = SceneNormalizer.normalizeToPlayerScale(glbRes.model)
              SkinProject(
                id = UUID.randomUUID().toString(),
                name = norm.name.ifBlank { "Imported Model" },
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                status = if (norm.bones.isNotEmpty()) ProjectStatus.RIGGED else ProjectStatus.DRAFT,
                model = norm,
                conversionProfile = ConversionProfile.forPreset(preferences.value.defaultPreset),
                animationMode = if (glbRes.animations.isNotEmpty()) AnimationMode.CUSTOM else AnimationMode.MINECRAFT_DEFAULT,
                customAnimations = glbRes.animations,
                activeCustomAnimationId = glbRes.animations.firstOrNull()?.id,
              )
            }
            low.endsWith(".obj") -> {
              val norm = SceneNormalizer.normalizeToPlayerScale(
                ObjMtlImporter.importBytes(
                  fileName = primary.first,
                  objBytes = primary.second,
                  resourceResolver = resolver,
                  fallbackImageDecoder = androidImageDecoder,
                  companionTextures = companionImageFiles,
                )
              )
              SkinProject(
                id = UUID.randomUUID().toString(),
                name = norm.name.ifBlank { "Imported OBJ" },
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                status = if (norm.bones.isNotEmpty()) ProjectStatus.RIGGED else ProjectStatus.DRAFT,
                model = norm,
                conversionProfile = ConversionProfile.forPreset(preferences.value.defaultPreset),
              )
            }
            low.endsWith(".bbmodel") -> {
              val norm = SceneNormalizer.normalizeToPlayerScale(
                BlockbenchImporter.importBytes(primary.first, primary.second)
              )
              SkinProject(
                id = UUID.randomUUID().toString(),
                name = norm.name.ifBlank { "Imported Blockbench" },
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                status = if (norm.bones.isNotEmpty()) ProjectStatus.RIGGED else ProjectStatus.DRAFT,
                model = norm,
                conversionProfile = ConversionProfile.forPreset(preferences.value.defaultPreset),
              )
            }
            low.endsWith(".json") -> {
              val companionTex = companionImageFiles.firstOrNull()?.let { (n, b) ->
                androidImageDecoder.decode(b, n)?.let { d ->
                  TextureAsset("tex_companion", n, d.width, d.height, d.argbPixels, n, d.hasTransparency)
                }
              }
              val norm = SceneNormalizer.normalizeToPlayerScale(
                BedrockGeometryImporter.importBytes(primary.first, primary.second, companionTex)
              )
              SkinProject(
                id = UUID.randomUUID().toString(),
                name = norm.name.ifBlank { "Imported Bedrock Geo" },
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                status = if (norm.bones.isNotEmpty()) ProjectStatus.RIGGED else ProjectStatus.DRAFT,
                model = norm,
                conversionProfile = ConversionProfile.forPreset(preferences.value.defaultPreset),
              )
            }
            low.endsWith(".png") || low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".webp") -> {
              val decoded = androidImageDecoder.decode(primary.second, primary.first)
                ?: throw IllegalArgumentException("Could not decode image '${primary.first}'.")
              val tex = TextureAsset(
                id = "tex_${UUID.randomUUID().toString().take(8)}",
                name = primary.first,
                width = decoded.width,
                height = decoded.height,
                argbPixels = decoded.argbPixels,
                sourceRelativePath = primary.first,
                hasTransparency = decoded.hasTransparency,
              )
              val humanoid = SceneNormalizer.normalizeToPlayerScale(
                StarterTemplates.createTexturedHumanoid(tex)
              )
              SkinProject(
                id = UUID.randomUUID().toString(),
                name = humanoid.name.ifBlank { "Imported Skin" },
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                status = ProjectStatus.RIGGED,
                model = humanoid,
                conversionProfile = ConversionProfile.forPreset(preferences.value.defaultPreset),
              )
            }
            else -> throw IllegalArgumentException(
              "Unsupported format '${primary.first}'. Supported: .glb, .gltf, .obj, .mtl, .bbmodel, .geo.json, .zip, .mcpack, .png, .jpg."
            )
          }
        }

        _activeTask.value = ActiveTaskProgress("Importing 3D Assets", "Saving local workspace snapshot...", 0.85f)
        projectRepo.saveProject(project, preservedSourceMap)
        openLoadedProject(project)
        _importDiagnosticProject.value = project
        _activeTask.value = null
        soundEngine.play(SoundCue.IMPORT_COMPLETE, preferences.value)
        onReady()
      } catch (ce: CancellationException) {
        _activeTask.value = null
        throw ce
      } catch (e: Exception) {
        _activeTask.value = null
        _bannerMessage.value = e.message ?: "Import failed."
        soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      }
    }
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return cursor.getString(idx)
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
  }

  // --- Editing & Segmentation Operations (with Undo/Redo & Autosave) ---

  private fun commitModelEdit(newModel: ModelAsset, newStatus: ProjectStatus? = null) {
    val proj = _currentProject.value ?: return
    history.pushCheckpoint(proj.model)
    _canUndo.value = history.canUndo
    _canRedo.value = history.canRedo
    val updated = proj.copy(
      model = newModel,
      status = newStatus ?: proj.status,
      updatedAtEpochMs = System.currentTimeMillis(),
      convertedGeometry = null,
      conversionReport = null,
    )
    _currentProject.value = updated
    _convertedPreviewModel.value = null
    _showConvertedInViewport.value = false
    _previewStandardSkin64.value = TextureAtlasBaker.bakeStandardSkin64x64(newModel, updated.slimModel)
    viewModelScope.launch { projectRepo.saveProject(updated) }
  }

  fun undo() {
    val proj = _currentProject.value ?: return
    val prev = history.undo(proj.model) ?: return
    _canUndo.value = history.canUndo
    _canRedo.value = history.canRedo
    val updated = proj.copy(model = prev, updatedAtEpochMs = System.currentTimeMillis())
    _currentProject.value = updated
    _selectedPartId.value = prev.parts.firstOrNull()?.id
    _selectedTriangles.value = emptySet()
    viewModelScope.launch { projectRepo.saveProject(updated) }
  }

  fun redo() {
    val proj = _currentProject.value ?: return
    val next = history.redo(proj.model) ?: return
    _canUndo.value = history.canUndo
    _canRedo.value = history.canRedo
    val updated = proj.copy(model = next, updatedAtEpochMs = System.currentTimeMillis())
    _currentProject.value = updated
    _selectedPartId.value = next.parts.firstOrNull()?.id
    _selectedTriangles.value = emptySet()
    viewModelScope.launch { projectRepo.saveProject(updated) }
  }

  fun selectPart(partId: String) {
    _selectedPartId.value = partId
    _selectedTriangles.value = emptySet()
  }

  fun addPickedTriangles(partId: String, tris: Set<Int>, floodFill: Boolean) {
    val proj = _currentProject.value ?: return
    val part = proj.model.parts.firstOrNull { it.id == partId } ?: return
    if (_selectedPartId.value != partId) {
      _selectedPartId.value = partId
      _selectedTriangles.value = emptySet()
    }
    val nextTris = if (floodFill && tris.isNotEmpty()) {
      _selectedTriangles.value + MeshSegmenter.selectConnectedRegion(part, tris.first())
    } else {
      _selectedTriangles.value + tris
    }
    _selectedTriangles.value = nextTris
  }

  fun clearTriangleSelection() {
    _selectedTriangles.value = emptySet()
  }

  fun applySymmetrySelection() {
    val proj = _currentProject.value ?: return
    val part = proj.model.parts.firstOrNull { it.id == _selectedPartId.value } ?: return
    val mirrored = MeshSegmenter.findSymmetricTriangles(part, _selectedTriangles.value)
    if (mirrored.isEmpty()) {
      _bannerMessage.value = "No symmetric counterpart faces detected across X=0."
    } else {
      _selectedTriangles.value = _selectedTriangles.value + mirrored
      _bannerMessage.value = "Added ${mirrored.size} symmetric counterpart faces."
    }
  }

  fun splitSelectedPartConnectedComponents() {
    val proj = _currentProject.value ?: return
    val part = proj.model.parts.firstOrNull { it.id == _selectedPartId.value } ?: return
    val islands = MeshSegmenter.splitConnectedComponents(part)
    if (islands.size <= 1) {
      _bannerMessage.value = "This part is one connected mesh. Use Brush/Flood selection or Cut Plane before separating."
      soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      return
    }
    val newParts = proj.model.parts.flatMap { if (it.id == part.id) islands else listOf(it) }
    commitModelEdit(proj.model.copy(parts = newParts), ProjectStatus.SEGMENTED)
    _selectedPartId.value = islands.first().id
    _bannerMessage.value = "Separated into ${islands.size} disconnected islands."
    soundEngine.play(SoundCue.SPLIT_APPLIED, preferences.value)
  }

  fun splitSelectedPartByMaterial() {
    val proj = _currentProject.value ?: return
    val part = proj.model.parts.firstOrNull { it.id == _selectedPartId.value } ?: return
    val split = MeshSegmenter.splitByMaterial(part)
    if (split.size <= 1) {
      _bannerMessage.value = "Part uses a single material."
      return
    }
    val newParts = proj.model.parts.flatMap { if (it.id == part.id) split else listOf(it) }
    commitModelEdit(proj.model.copy(parts = newParts), ProjectStatus.SEGMENTED)
    _selectedPartId.value = split.first().id
    soundEngine.play(SoundCue.SPLIT_APPLIED, preferences.value)
  }

  fun separateSelectedTriangles(newPartName: String) {
    val proj = _currentProject.value ?: return
    val part = proj.model.parts.firstOrNull { it.id == _selectedPartId.value } ?: return
    val sel = _selectedTriangles.value
    if (sel.isEmpty()) {
      _bannerMessage.value = "Select faces with Brush or Flood Region before choosing Separate."
      soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      return
    }
    val (selPart, remPart) = MeshSegmenter.splitByTriangles(
      part = part,
      selectedTriangles = sel,
      selectedName = newPartName.trim().ifBlank { "${part.name}_split" },
    )
    if (selPart == null) return
    val replacement = listOfNotNull(remPart, selPart)
    val newParts = proj.model.parts.flatMap { if (it.id == part.id) replacement else listOf(it) }
    commitModelEdit(proj.model.copy(parts = newParts), ProjectStatus.SEGMENTED)
    _selectedPartId.value = selPart.id
    _selectedTriangles.value = emptySet()
    soundEngine.play(SoundCue.SPLIT_APPLIED, preferences.value)
  }

  fun previewCutPlane(plane: CutPlane?, generateCap: Boolean) {
    _cutPlanePreview.value = plane
    if (plane == null) {
      _cutPreviewResult.value = null
      return
    }
    val proj = _currentProject.value ?: return
    val part = proj.model.parts.firstOrNull { it.id == _selectedPartId.value } ?: return
    _cutPreviewResult.value = MeshSegmenter.sliceByCutPlane(part, plane, generateCap)
  }

  fun commitCutPlane() {
    val proj = _currentProject.value ?: return
    val part = proj.model.parts.firstOrNull { it.id == _selectedPartId.value } ?: return
    val result = _cutPreviewResult.value ?: return
    val replacement = listOfNotNull(result.backPart, result.frontPart)
    if (replacement.size <= 1) {
      _bannerMessage.value = "Cut plane did not intersect '${part.name}'."
      return
    }
    val newParts = proj.model.parts.flatMap { if (it.id == part.id) replacement else listOf(it) }
    commitModelEdit(proj.model.copy(parts = newParts), ProjectStatus.SEGMENTED)
    _selectedPartId.value = replacement.last().id
    _cutPlanePreview.value = null
    _cutPreviewResult.value = null
    _bannerMessage.value = "Cut applied (${result.cutEdgeCount} boundary edges, ${result.capTrianglesAdded} cap tris)."
    soundEngine.play(SoundCue.SPLIT_APPLIED, preferences.value)
  }

  fun renamePart(partId: String, name: String) {
    val clean = name.trim().ifBlank { return }
    val proj = _currentProject.value ?: return
    val parts = proj.model.parts.map { if (it.id == partId) it.copy(name = clean) else it }
    commitModelEdit(proj.model.copy(parts = parts))
  }

  fun togglePartVisible(partId: String) {
    val proj = _currentProject.value ?: return
    val parts = proj.model.parts.map { if (it.id == partId) it.copy(visible = !it.visible) else it }
    commitModelEdit(proj.model.copy(parts = parts))
  }

  fun isolatePart(partId: String) {
    val proj = _currentProject.value ?: return
    val alreadyIsolated = proj.model.parts.count { it.visible } == 1 && proj.model.parts.firstOrNull { it.id == partId }?.visible == true
    val parts = proj.model.parts.map { it.copy(visible = if (alreadyIsolated) true else it.id == partId) }
    commitModelEdit(proj.model.copy(parts = parts))
  }

  fun duplicatePart(partId: String) {
    val proj = _currentProject.value ?: return
    val src = proj.model.parts.firstOrNull { it.id == partId } ?: return
    val copy = src.copy(id = "part_${UUID.randomUUID().toString().take(8)}", name = "${src.name}_copy")
    commitModelEdit(proj.model.copy(parts = proj.model.parts + copy))
    _selectedPartId.value = copy.id
  }

  fun deletePart(partId: String) {
    val proj = _currentProject.value ?: return
    if (proj.model.parts.size <= 1) {
      _bannerMessage.value = "Cannot delete the last remaining mesh part."
      return
    }
    val remaining = proj.model.parts.filterNot { it.id == partId }
    commitModelEdit(proj.model.copy(parts = remaining))
    _selectedPartId.value = remaining.firstOrNull()?.id
  }

  fun mergePartWithNext(partId: String) {
    val proj = _currentProject.value ?: return
    val idx = proj.model.parts.indexOfFirst { it.id == partId }
    if (idx < 0 || proj.model.parts.size < 2) return
    val otherIdx = if (idx + 1 < proj.model.parts.size) idx + 1 else idx - 1
    val a = proj.model.parts[idx]
    val b = proj.model.parts[otherIdx]
    val merged = MeshSegmenter.mergeParts(listOf(a, b), a.name)
    val nextList = proj.model.parts.filterIndexed { i, _ -> i != idx && i != otherIdx } + merged
    commitModelEdit(proj.model.copy(parts = nextList), ProjectStatus.SEGMENTED)
    _selectedPartId.value = merged.id
  }

  // --- Rigging & Pivots ---

  fun runGuidedAutoRig() {
    val proj = _currentProject.value ?: return
    val (riggedModel, mapping) = RigEngine.autoGuidedRig(proj.model)
    commitModelEdit(riggedModel, ProjectStatus.RIGGED)
    _currentProject.value = _currentProject.value?.copy(rigMapping = mapping)
    _bannerMessage.value = "Guided Auto-Rig mapped ${riggedModel.parts.size} part(s) to ${riggedModel.bones.size} Bedrock bones."
    soundEngine.play(SoundCue.SPLIT_APPLIED, preferences.value)
  }

  fun assignPartToBone(partId: String, boneId: String) {
    val proj = _currentProject.value ?: return
    val parts = proj.model.parts.map { if (it.id == partId) it.copy(assignedBoneId = boneId) else it }
    commitModelEdit(proj.model.copy(parts = parts), ProjectStatus.RIGGED)
  }

  fun updateBone(boneId: String, transform: (Bone) -> Bone) {
    val proj = _currentProject.value ?: return
    val bones = proj.model.bones.map { if (it.id == boneId) transform(it) else it }
    commitModelEdit(proj.model.copy(bones = bones), ProjectStatus.RIGGED)
  }

  fun addCustomBone(name: String, targetType: BedrockBoneType = BedrockBoneType.ACCESSORY, explicitParentId: String? = null) {
    val proj = _currentProject.value ?: return
    val clean = name.trim().ifBlank { "${targetType.id}_${proj.model.bones.size}" }
    val activePart = proj.model.parts.firstOrNull { it.id == _selectedPartId.value }
    val newBone = if (activePart != null) {
      RigEngine.createChildBoneForPart(
        existingBones = proj.model.bones,
        part = activePart,
        boneType = targetType,
        preferredName = clean,
        explicitParentId = explicitParentId,
      )
    } else {
      val parentId = explicitParentId
        ?: targetType.defaultParent?.let { pBedrock ->
          proj.model.bones.firstOrNull { it.targetBedrockBone.id == pBedrock }?.id
        }
        ?: proj.model.bones.firstOrNull { it.targetBedrockBone == BedrockBoneType.BODY }?.id
      Bone(
        id = "bone_${UUID.randomUUID().toString().take(8)}",
        name = clean,
        parentId = parentId,
        pivot = Vec3(0f, 1.2f, 0f),
        targetBedrockBone = targetType,
      )
    }
    val nextParts = if (activePart != null) {
      proj.model.parts.map { if (it.id == activePart.id) it.copy(assignedBoneId = newBone.id) else it }
    } else proj.model.parts
    commitModelEdit(proj.model.copy(bones = proj.model.bones + newBone, parts = nextParts), ProjectStatus.RIGGED)
    _bannerMessage.value = "Created joint bone '${newBone.name}' (${targetType.displayName})."
    soundEngine.play(SoundCue.SPLIT_APPLIED, preferences.value)
  }

  fun snapBonePivotToPart(boneId: String, partId: String?) {
    val proj = _currentProject.value ?: return
    val bone = proj.model.bones.firstOrNull { it.id == boneId } ?: return
    val part = (partId?.let { id -> proj.model.parts.firstOrNull { it.id == id } }
      ?: proj.model.parts.firstOrNull { it.assignedBoneId == boneId })
      ?: return
    val smartPivot = RigEngine.computeSmartPivotForPart(part, bone.targetBedrockBone)
    updateBone(boneId) { it.copy(pivot = smartPivot) }
    _bannerMessage.value = "Snapped '${bone.name}' joint pivot to '${part.name}'."
  }

  fun deleteBone(boneId: String) {
    val proj = _currentProject.value ?: return
    val target = proj.model.bones.firstOrNull { it.id == boneId } ?: return
    if (proj.model.bones.size <= 1) return
    val fallbackParent = target.parentId
    val fallbackAssign = target.parentId
      ?: proj.model.bones.firstOrNull { it.id != boneId && it.targetBedrockBone == BedrockBoneType.BODY }?.id
      ?: proj.model.bones.firstOrNull { it.id != boneId }?.id
    val nextBones = proj.model.bones
      .filterNot { it.id == boneId }
      .map { if (it.parentId == boneId) it.copy(parentId = fallbackParent) else it }
    val nextParts = proj.model.parts.map {
      if (it.assignedBoneId == boneId) it.copy(assignedBoneId = fallbackAssign) else it
    }
    commitModelEdit(proj.model.copy(bones = nextBones, parts = nextParts), ProjectStatus.RIGGED)
  }

  // --- Direct Texture Upload & UV Tools ---

  fun applyTextureFromUri(
    uri: Uri,
    targetPartId: String? = null,
    targetMaterialId: String? = null,
  ) {
    val proj = _currentProject.value ?: return
    viewModelScope.launch {
      try {
        val ctx = getApplication<Application>()
        val tex = withContext(Dispatchers.IO) {
          val fileName = queryDisplayName(ctx, uri) ?: "skin_texture.png"
          val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read selected image file.")
          val decoded = androidImageDecoder.decode(bytes, fileName)
            ?: throw IllegalArgumentException("Unsupported image format for '$fileName'. Use PNG, JPG, or WebP.")
          TextureAsset(
            id = "tex_user_${UUID.randomUUID().toString().take(8)}",
            name = fileName,
            width = decoded.width,
            height = decoded.height,
            argbPixels = decoded.argbPixels,
            sourceRelativePath = fileName,
            hasTransparency = decoded.hasTransparency,
          )
        }
        val nextModel = TextureAtlasBaker.applyTextureToModel(
          model = proj.model,
          newTexture = tex,
          targetPartId = targetPartId,
          targetMaterialId = targetMaterialId,
        )
        commitModelEdit(nextModel)
        val scopeDesc = when {
          targetPartId != null -> "selected part"
          targetMaterialId != null -> "material"
          else -> "entire skin"
        }
        _bannerMessage.value = "Applied '${tex.name}' (${tex.width}x${tex.height}) to $scopeDesc."
        soundEngine.play(SoundCue.IMPORT_COMPLETE, preferences.value)
      } catch (e: Exception) {
        _bannerMessage.value = "Texture upload failed: ${e.message}"
        soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      }
    }
  }

  fun flipUvsVertical(targetPartId: String? = null) {
    val proj = _currentProject.value ?: return
    val nextModel = TextureAtlasBaker.flipModelUvsV(proj.model, targetPartId)
    commitModelEdit(nextModel)
    _bannerMessage.value = if (targetPartId != null) "Flipped V UVs on selected part." else "Flipped V UVs on all parts."
  }

  fun transformPartUvs(
    targetPartId: String?,
    offsetU: Float,
    offsetV: Float,
    scaleU: Float,
    scaleV: Float,
    rotateDeg: Float,
  ) {
    val proj = _currentProject.value ?: return
    val nextModel = TextureAtlasBaker.transformPartUvs(
      model = proj.model,
      targetPartId = targetPartId,
      offsetU = offsetU,
      offsetV = offsetV,
      scaleU = scaleU,
      scaleV = scaleV,
      rotateDeg = rotateDeg,
    )
    commitModelEdit(nextModel)
    _bannerMessage.value = if (targetPartId != null) "Transformed UVs on selected part." else "Transformed UVs on entire model."
  }

  fun paintTexturePixel(
    textureId: String?,
    normX: Float,
    normY: Float,
    argb: Int,
    brushRadiusPx: Int = 1,
    commitSave: Boolean = true,
  ) {
    val proj = _currentProject.value ?: return
    val nextModel = TextureAtlasBaker.paintTexturePixel(
      model = proj.model,
      textureId = textureId,
      normX = normX,
      normY = normY,
      argb = argb,
      brushRadiusPx = brushRadiusPx,
    )
    if (commitSave) {
      commitModelEdit(nextModel)
    } else {
      val updated = proj.copy(model = nextModel, updatedAtEpochMs = System.currentTimeMillis())
      _currentProject.value = updated
      _previewStandardSkin64.value = TextureAtlasBaker.bakeStandardSkin64x64(nextModel, updated.slimModel)
    }
  }

  fun exportTexturePngToSafUri(texture: TextureAsset, uri: Uri) {
    viewModelScope.launch {
      try {
        val bytes = withContext(Dispatchers.Default) {
          PngCodec.encodeRgba(texture.width, texture.height, texture.argbPixels)
        }
        withContext(Dispatchers.IO) {
          getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        }
        _bannerMessage.value = "Exported PNG '${texture.name}' (${texture.width}x${texture.height})."
        soundEngine.play(SoundCue.EXPORT_COMPLETE, preferences.value)
      } catch (e: Exception) {
        _bannerMessage.value = "PNG export failed: ${e.message}"
        soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      }
    }
  }

  fun getProjectThumbnailFile(projectId: String): File = projectRepo.getThumbnailFile(projectId)

  // --- Animation & Custom Particle Emitters ---

  private fun updateProjectMeta(transform: (SkinProject) -> SkinProject) {
    val proj = _currentProject.value ?: return
    val updated = transform(proj).copy(updatedAtEpochMs = System.currentTimeMillis())
    _currentProject.value = updated
    viewModelScope.launch { projectRepo.saveProject(updated) }
  }

  fun setAnimationMode(mode: AnimationMode) {
    val proj = _currentProject.value ?: return
    if (mode == AnimationMode.CUSTOM && proj.customAnimations.isEmpty()) {
      val autoClip = RigEngine.autoGenerateCustomAnimationClip(proj.model.bones)
      updateProjectMeta {
        it.copy(
          animationMode = mode,
          customAnimations = listOf(autoClip),
          activeCustomAnimationId = autoClip.id,
        )
      }
      _bannerMessage.value = "Created custom animation with ${autoClip.tracks.size} bone track(s)."
    } else {
      updateProjectMeta { it.copy(animationMode = mode) }
    }
  }

  fun setDefaultMinecraftAnim(anim: MinecraftDefaultAnimation) {
    updateProjectMeta { it.copy(animationMode = AnimationMode.MINECRAFT_DEFAULT, defaultMinecraftAnim = anim) }
  }

  fun autoPopulateCustomClip() {
    val proj = _currentProject.value ?: return
    val clip = RigEngine.autoGenerateCustomAnimationClip(proj.model.bones, "Auto Motion (${proj.model.bones.size} bones)")
    updateProjectMeta {
      val existing = it.customAnimations.filterNot { c -> c.id == it.activeCustomAnimationId }
      it.copy(
        animationMode = AnimationMode.CUSTOM,
        customAnimations = existing + clip,
        activeCustomAnimationId = clip.id,
      )
    }
    _bannerMessage.value = "Auto-rigged motion for ${clip.tracks.size} bones (wings/wheels/sword/spikes)."
    soundEngine.play(SoundCue.SPLIT_APPLIED, preferences.value)
  }

  fun upsertBoneAnimationTrack(track: BoneAnimationTrack) {
    val proj = _currentProject.value ?: return
    val activeId = proj.activeCustomAnimationId
    val existingClip = proj.customAnimations.firstOrNull { it.id == activeId } ?: proj.customAnimations.firstOrNull()
    if (existingClip == null) {
      val clip = CustomAnimationClip(
        id = "anim_${UUID.randomUUID().toString().take(8)}",
        name = "Custom Clip 1",
        tracks = listOf(track),
      )
      updateProjectMeta {
        it.copy(
          animationMode = AnimationMode.CUSTOM,
          customAnimations = listOf(clip),
          activeCustomAnimationId = clip.id,
        )
      }
    } else {
      val nextTracks = existingClip.tracks.filterNot { it.boneId == track.boneId } + track
      val updatedClip = existingClip.copy(tracks = nextTracks)
      updateProjectMeta {
        it.copy(
          animationMode = AnimationMode.CUSTOM,
          customAnimations = it.customAnimations.map { c -> if (c.id == updatedClip.id) updatedClip else c },
          activeCustomAnimationId = updatedClip.id,
        )
      }
    }
  }

  fun addBoneKeyframe(boneId: String, timeSec: Float, rotationDeg: Vec3) {
    val proj = _currentProject.value ?: return
    val existingClip = proj.customAnimations.firstOrNull { it.id == proj.activeCustomAnimationId }
      ?: proj.customAnimations.firstOrNull()
    val oldTrack = existingClip?.tracks?.firstOrNull { it.boneId == boneId }
      ?: BoneAnimationTrack(boneId = boneId)
    val nextKfs = (oldTrack.keyframes.filterNot { kotlin.math.abs(it.timeSec - timeSec) < 0.05f } +
      BoneKeyframe(timeSec = timeSec.coerceIn(0f, 4f), rotationDeg = rotationDeg))
      .sortedBy { it.timeSec }
    upsertBoneAnimationTrack(oldTrack.copy(keyframes = nextKfs))
    _bannerMessage.value = "Recorded keyframe at ${"%.2f".format(timeSec)}s."
  }

  fun addParticleAttachment(boneId: String, preset: ParticlePreset, customName: String = "") {
    val proj = _currentProject.value ?: return
    val bone = proj.model.bones.firstOrNull { it.id == boneId } ?: proj.model.bones.firstOrNull() ?: return
    val attachment = ParticleAttachment(
      id = "pt_${UUID.randomUUID().toString().take(8)}",
      name = customName.trim().ifBlank { "${preset.label} (${bone.name})" },
      boneId = bone.id,
      preset = preset,
      particleIdentifier = if (preset.isCustomJson) "mineskin:fx_${UUID.randomUUID().toString().take(6)}" else preset.bedrockId,
      isCustomJson = preset.isCustomJson,
      colorArgb = preset.defaultColorArgb,
    )
    updateProjectMeta { it.copy(particleAttachments = it.particleAttachments + attachment) }
    _bannerMessage.value = "Attached ${attachment.name} to '${bone.name}'."
    soundEngine.play(SoundCue.IMPORT_COMPLETE, preferences.value)
  }

  fun updateParticleAttachment(id: String, transform: (ParticleAttachment) -> ParticleAttachment) {
    updateProjectMeta { proj ->
      proj.copy(particleAttachments = proj.particleAttachments.map { if (it.id == id) transform(it) else it })
    }
  }

  fun removeParticleAttachment(id: String) {
    updateProjectMeta { proj ->
      proj.copy(particleAttachments = proj.particleAttachments.filterNot { it.id == id })
    }
  }

  // --- Conversion & Texture Baking ---

  fun updateConversionProfile(profile: ConversionProfile) {
    val proj = _currentProject.value ?: return
    val updated = proj.copy(conversionProfile = profile, updatedAtEpochMs = System.currentTimeMillis())
    _currentProject.value = updated
    viewModelScope.launch { projectRepo.saveProject(updated) }
  }

  fun toggleSlimModel(slim: Boolean) {
    val proj = _currentProject.value ?: return
    val updated = proj.copy(slimModel = slim, updatedAtEpochMs = System.currentTimeMillis())
    _currentProject.value = updated
    _previewStandardSkin64.value = TextureAtlasBaker.bakeStandardSkin64x64(updated.model, slim)
    viewModelScope.launch { projectRepo.saveProject(updated) }
  }

  fun toggleIncludeSourceInBundle(include: Boolean) {
    val proj = _currentProject.value ?: return
    val updated = proj.copy(includeSourceInBundle = include, updatedAtEpochMs = System.currentTimeMillis())
    _currentProject.value = updated
    viewModelScope.launch { projectRepo.saveProject(updated) }
  }

  fun bakeAtlasAndConvert(onFinished: () -> Unit = {}) {
    val proj = _currentProject.value ?: return
    activeJob?.cancel()
    activeJob = viewModelScope.launch {
      try {
        _activeTask.value = ActiveTaskProgress("Converting to Bedrock Geometry", "Normalizing scene & bone hierarchy...", 0.25f)
        val output = withContext(Dispatchers.Default) {
          _activeTask.value = ActiveTaskProgress("Converting to Bedrock Geometry", "Voxelizing & greedy-merging cuboids...", 0.6f)
          BedrockConverter.convert(proj.model, proj.conversionProfile)
        }
        _activeTask.value = ActiveTaskProgress("Converting to Bedrock Geometry", "Saving converted geometry & atlas...", 0.9f)
        val updated = proj.copy(
          status = ProjectStatus.CONVERTED,
          updatedAtEpochMs = System.currentTimeMillis(),
          convertedGeometry = output.geometry,
          bakedAtlasTexture = output.bakedTexture,
          conversionReport = output.report,
        )
        _currentProject.value = updated
        _convertedPreviewModel.value = output.previewModel
        _showConvertedInViewport.value = true
        projectRepo.saveProject(updated)
        _activeTask.value = null
        _bannerMessage.value = "Converted to ${output.geometry.totalCubes} cuboids (${output.report.complexityRating.label})."
        soundEngine.play(SoundCue.IMPORT_COMPLETE, preferences.value)
        onFinished()
      } catch (ce: CancellationException) {
        _activeTask.value = null
        throw ce
      } catch (e: Exception) {
        _activeTask.value = null
        _bannerMessage.value = "Conversion failed: ${e.message}"
        soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      }
    }
  }

  // --- Export & Validation ---

  fun prepareExport(route: ExportRoute) {
    _exportRoute.value = route
    val proj = _currentProject.value ?: return
    activeJob?.cancel()
    activeJob = viewModelScope.launch {
      _activeTask.value = ActiveTaskProgress("Validating Export Package", "Building ${route.title}...", 0.45f)
      val sourceEntries = if (route == ExportRoute.SOURCE_PROJECT_BUNDLE && proj.includeSourceInBundle) {
        projectRepo.loadPreservedSourceFiles(proj.id).map { (name, bytes) -> ExportFileEntry(name, bytes) }
      } else emptyList()

      val (pkg, issues) = withContext(Dispatchers.Default) {
        val p = BedrockPackExporter.buildExportPackage(proj, route, sourceEntries)
        val v = PackageValidator.validateProjectAndPackage(proj, p)
        p to v
      }
      _exportPackage.value = pkg
      _validationIssues.value = issues
      _activeTask.value = null
      if (issues.any { it.severity == ValidationSeverity.ERROR }) {
        soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      }
    }
  }

  fun writeExportToSafUri(uri: Uri) {
    val pkg = _exportPackage.value ?: return
    viewModelScope.launch {
      try {
        val bytes = withContext(Dispatchers.Default) { BedrockPackExporter.writeZipBytes(pkg.files) }
        withContext(Dispatchers.IO) {
          getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        }
        _bannerMessage.value = "Exported ${pkg.fileName} (${bytes.size / 1024} KB)."
        soundEngine.play(SoundCue.EXPORT_COMPLETE, preferences.value)
      } catch (e: Exception) {
        _bannerMessage.value = "Export failed: ${e.message}"
        soundEngine.play(SoundCue.WARNING_ERROR, preferences.value)
      }
    }
  }

  fun buildShareFileUri(): Uri? {
    val pkg = _exportPackage.value ?: return null
    val ctx = getApplication<Application>()
    val shareDir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val outFile = File(shareDir, pkg.fileName)
    val bytes = BedrockPackExporter.writeZipBytes(pkg.files)
    outFile.writeBytes(bytes)
    val authority = ctx.getString(R.string.file_provider_authority)
    return FileProvider.getUriForFile(ctx, authority, outFile)
  }

  // --- Compatibility Center ---

  fun assessCompatibility(versionInput: String, platform: MinecraftPlatform, route: ExportRoute): CompatibilityAssessment {
    return CompatibilityEngine.assess(versionInput, platform, route, testReports.value)
  }

  fun recordTestReport(
    rawVersion: String,
    platform: MinecraftPlatform,
    route: ExportRoute,
    preset: ProfilePreset,
    renderResult: String,
    animationResult: String,
    heldItemResult: String,
    transparencyResult: String,
    notes: String,
  ) {
    viewModelScope.launch {
      val report = BedrockTestReport(
        id = UUID.randomUUID().toString(),
        recordedAtEpochMs = System.currentTimeMillis(),
        bedrockVersionInput = rawVersion.trim(),
        normalizedVersion = CompatibilityEngine.normalizeVersion(rawVersion),
        platform = platform,
        route = route,
        profilePreset = preset,
        renderResult = renderResult,
        animationResult = animationResult,
        heldItemResult = heldItemResult,
        transparencyResult = transparencyResult,
        notesOrErrorLog = notes.trim(),
      )
      projectRepo.saveTestReport(report)
      _bannerMessage.value = "Recorded test report for Bedrock ${report.normalizedVersion} (${platform.label})."
      soundEngine.play(SoundCue.IMPORT_COMPLETE, preferences.value)
    }
  }

  fun clearAllLocalData() {
    viewModelScope.launch {
      projectRepo.clearAllLocalProjects()
      _currentProject.value = null
      _bannerMessage.value = "Cleared all local projects and test reports."
    }
  }
}
