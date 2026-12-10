package com.mineskin4d.desktop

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
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.MinecraftPlatform
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.ProfilePreset
import com.mineskin4d.core.model.ProjectStatus
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.scene.SceneNormalizer
import com.mineskin4d.core.segmentation.MeshSegmenter
import com.mineskin4d.core.texture.DecodedImage
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.validation.PackageValidator
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import javax.imageio.ImageIO
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.cos
import kotlin.math.sin

private val BG_DARK = Color(0x0B, 0x0C, 0x12)
private val SURFACE = Color(0x15, 0x17, 0x22)
private val BORDER_COL = Color(0x2B, 0x30, 0x45)
private val TEXT_MAIN = Color(0xF3, 0xF4, 0xFA)
private val TEXT_MUTED = Color(0x9D, 0xA3, 0xBC)
private val ACCENT_VIOLET = Color(0x9D, 0x6C, 0xFF)
private val ACCENT_CYAN = Color(0x38, 0xBD, 0xF8)

fun loadDesktopModelFile(file: File): ModelAsset {
  val bytes = file.readBytes()
  val parentDir = file.parentFile
  val resolver = ExternalResourceResolver { relPath ->
    val clean = relPath.replace("\\", "/").substringAfterLast("/")
    val candidate = File(parentDir, clean)
    if (candidate.exists() && candidate.isFile) candidate.readBytes() else null
  }
  val imageDecoder = ImageBytesDecoder { raw, _ ->
    PngCodec.decodeRgba(raw) ?: decodeViaImageIo(raw)
  }
  val lower = file.name.lowercase()
  return when {
    lower.endsWith(".glb") || lower.endsWith(".gltf") ->
      GlbGltfImporter.importBytes(file.name, bytes, resolver, imageDecoder)
    lower.endsWith(".obj") ->
      ObjMtlImporter.importBytes(file.name, bytes, resolver, imageDecoder)
    lower.endsWith(".bbmodel") ->
      BlockbenchImporter.importBytes(file.name, bytes)
    lower.endsWith(".json") ->
      BedrockGeometryImporter.importBytes(file.name, bytes)
    else -> throw IllegalArgumentException("Unsupported format: ${file.name}")
  }
}

private fun decodeViaImageIo(bytes: ByteArray): DecodedImage? {
  val img: BufferedImage = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
  val w = img.width
  val h = img.height
  val pixels = IntArray(w * h)
  img.getRGB(0, 0, w, h, pixels, 0, w)
  val hasAlpha = pixels.any { ((it ushr 24) and 0xFF) < 250 }
  return DecodedImage(
    width = w,
    height = h,
    argbPixels = pixels,
    hasTransparency = hasAlpha,
  )
}

class WireframeViewportPanel : JPanel() {
  var model: ModelAsset? = null
    set(value) {
      field = value
      repaint()
    }

  private var yawDeg = 35.0
  private var pitchDeg = -18.0
  private var zoom = 140.0
  private var lastX = 0
  private var lastY = 0

  init {
    background = BG_DARK
    preferredSize = Dimension(680, 520)
    val mouse = object : MouseAdapter() {
      override fun mousePressed(e: MouseEvent) {
        lastX = e.x
        lastY = e.y
      }

      override fun mouseDragged(e: MouseEvent) {
        yawDeg += (e.x - lastX) * 0.65
        pitchDeg = (pitchDeg + (e.y - lastY) * 0.65).coerceIn(-85.0, 85.0)
        lastX = e.x
        lastY = e.y
        repaint()
      }

      override fun mouseWheelMoved(e: MouseWheelEvent) {
        zoom = (zoom - e.preciseWheelRotation * 16.0).coerceIn(50.0, 420.0)
        repaint()
      }
    }
    addMouseListener(mouse)
    addMouseMotionListener(mouse)
    addMouseWheelListener(mouse)
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val g2 = g as Graphics2D
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

    val cx = width / 2.0
    val cy = height * 0.62

    // Floor grid
    g2.color = Color(0x1E, 0x22, 0x33)
    for (i in -4..4) {
      val a = project(Vec3(i * 0.25f, 0f, -1f), cx, cy)
      val b = project(Vec3(i * 0.25f, 0f, 1f), cx, cy)
      g2.drawLine(a.first, a.second, b.first, b.second)
      val c = project(Vec3(-1f, 0f, i * 0.25f), cx, cy)
      val d = project(Vec3(1f, 0f, i * 0.25f), cx, cy)
      g2.drawLine(c.first, c.second, d.first, d.second)
    }

    val current = model ?: return
    val stride = if (current.totalTriangles > 1500) 2 else 1
    current.parts.filter { it.visible }.forEachIndexed { idx, part ->
      g2.color = if (idx % 2 == 0) ACCENT_VIOLET else ACCENT_CYAN
      part.triangles.forEachIndexed { tIdx, tri ->
        if (tIdx % stride != 0) return@forEachIndexed
        val p0 = project(part.vertices[tri.i0].position, cx, cy)
        val p1 = project(part.vertices[tri.i1].position, cx, cy)
        val p2 = project(part.vertices[tri.i2].position, cx, cy)
        g2.drawLine(p0.first, p0.second, p1.first, p1.second)
        g2.drawLine(p1.first, p1.second, p2.first, p2.second)
        g2.drawLine(p2.first, p2.second, p0.first, p0.second)
      }
    }
  }

  private fun project(v: Vec3, cx: Double, cy: Double): Pair<Int, Int> {
    val yr = Math.toRadians(yawDeg)
    val pr = Math.toRadians(pitchDeg)
    val x1 = v.x * cos(yr) + v.z * sin(yr)
    val z1 = -v.x * sin(yr) + v.z * cos(yr)
    val y2 = v.y * cos(pr) - z1 * sin(pr)
    return (cx + x1 * zoom).toInt() to (cy - y2 * zoom).toInt()
  }
}

class MineSkinDesktopWindow : JFrame("MineSkin 4D — Desktop Companion (Shared :core)") {
  private var project: SkinProject = createProject(StarterTemplates.createIronSentinelRigged())
  private var showConverted = false
  private val viewport = WireframeViewportPanel()
  private val logArea = JTextArea(12, 36)
  private val presetBox = JComboBox(ProfilePreset.entries.toTypedArray())
  private val routeBox = JComboBox(ExportRoute.entries.toTypedArray())
  private val versionField = JTextField("26.70", 12)

  init {
    defaultCloseOperation = EXIT_ON_CLOSE
    size = Dimension(1120, 720)
    layout = BorderLayout(10, 10)
    contentPane.background = BG_DARK

    presetBox.selectedItem = ProfilePreset.ENHANCED_4D
    logArea.isEditable = false
    logArea.background = SURFACE
    logArea.foreground = TEXT_MAIN
    logArea.font = Font("Monospaced", Font.PLAIN, 12)
    logArea.lineWrap = true
    logArea.wrapStyleWord = true

    val topBar = JPanel().apply {
      background = SURFACE
      border = BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_COL)
      add(styledButton("Import 3D Model") { onImportFile() })
      add(styledButton("Load Mascot (Single Mesh)") {
        project = createProject(SceneNormalizer.normalizeToPlayerScale(StarterTemplates.createSingleMeshMascot()))
        showConverted = false
        refreshUi("Loaded unsegmented single-mesh mascot template.")
      })
      add(styledButton("Split Components") { onSplitConnected() })
      add(styledButton("Auto-Rig") { onAutoRig() })
      add(styledButton("Convert Geometry") { onConvert() })
      add(styledButton("Toggle Preview") {
        showConverted = !showConverted
        refreshUi(if (showConverted) "Showing converted cuboid preview." else "Showing source mesh.")
      })
    }

    val sidePanel = JPanel(BorderLayout(8, 8)).apply {
      background = SURFACE
      preferredSize = Dimension(380, 600)
      border = BorderFactory.createEmptyBorder(12, 12, 12, 12)

      val controls = JPanel(GridLayout(0, 1, 6, 6)).apply {
        background = SURFACE
        add(styledLabel("Conversion Preset (MineSkin Complexity):"))
        add(presetBox)
        add(styledLabel("Export Route:"))
        add(routeBox)
        add(styledLabel("Target Bedrock Version (e.g. 26.70, 1.26.66):"))
        add(versionField)
        add(styledButton("Check Compatibility & Validate") { onCheckCompatAndValidate() })
        add(styledButton("Export Package (.mcpack / .zip)") { onExport() })
      }
      add(controls, BorderLayout.NORTH)
      add(JScrollPane(logArea), BorderLayout.CENTER)
    }

    add(topBar, BorderLayout.NORTH)
    add(viewport, BorderLayout.CENTER)
    add(sidePanel, BorderLayout.EAST)

    refreshUi("MineSkin 4D Desktop Companion ready (shared :core pipeline). Drag viewport to orbit; wheel to zoom.")
  }

  private fun createProject(model: ModelAsset): SkinProject {
    val now = System.currentTimeMillis()
    return SkinProject(
      id = UUID.randomUUID().toString(),
      name = model.name.take(32),
      createdAtEpochMs = now,
      updatedAtEpochMs = now,
      model = SceneNormalizer.normalizeToPlayerScale(model),
    )
  }

  private fun onImportFile() {
    val chooser = JFileChooser().apply {
      fileFilter = FileNameExtensionFilter(
        "3D Models (*.glb, *.gltf, *.obj, *.bbmodel, *.json)",
        "glb", "gltf", "obj", "bbmodel", "json",
      )
    }
    if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
    runCatching { loadDesktopModelFile(chooser.selectedFile) }
      .onSuccess { model ->
        project = createProject(model)
        showConverted = false
        refreshUi("Imported ${model.sourceFileName}: ${model.parts.size} parts, ${model.totalTriangles} tris, ${model.bones.size} bones.")
      }
      .onFailure { err ->
        JOptionPane.showMessageDialog(this, err.message ?: "Import failed", "Import Error", JOptionPane.ERROR_MESSAGE)
      }
  }

  private fun onSplitConnected() {
    val parts = project.model.parts.flatMap { MeshSegmenter.splitConnectedComponents(it) }
    project = project.copy(
      status = ProjectStatus.SEGMENTED,
      model = project.model.copy(parts = parts),
      convertedGeometry = null,
    )
    showConverted = false
    refreshUi("Connected-component split complete -> ${parts.size} mesh parts.")
  }

  private fun onAutoRig() {
    val (rigged, mapping) = RigEngine.autoGuidedRig(project.model)
    project = project.copy(
      status = ProjectStatus.RIGGED,
      model = rigged,
      rigMapping = mapping,
    )
    refreshUi("Guided auto-rig mapped ${mapping.partToBoneId.size} parts across ${rigged.bones.size} bones.")
  }

  private fun onConvert() {
    val preset = (presetBox.selectedItem as? ProfilePreset) ?: ProfilePreset.ENHANCED_4D
    val profile = ConversionProfile.forPreset(preset)
    val output = BedrockConverter.convert(project.model, profile)
    project = project.copy(
      status = ProjectStatus.CONVERTED,
      conversionProfile = profile,
      convertedGeometry = output.geometry,
      bakedAtlasTexture = output.bakedTexture,
      conversionReport = output.report,
    )
    showConverted = true
    refreshUi(
      "Converted [${preset.title}] -> ${output.report.outputCubes} cuboids across ${output.report.outputBones} bones " +
        "(hash ${output.report.deterministicHash}, ${output.report.complexityRating.label})."
    )
  }

  private fun onCheckCompatAndValidate() {
    val route = (routeBox.selectedItem as? ExportRoute) ?: ExportRoute.STANDARD_SKIN_PACK
    val assessment = CompatibilityEngine.assess(versionField.text, MinecraftPlatform.WINDOWS, route)
    val pkg = BedrockPackExporter.buildExportPackage(project, route)
    val issues = PackageValidator.validateProjectAndPackage(project, pkg)
    val sb = StringBuilder()
    sb.appendLine("Compatibility [${assessment.normalizedVersion}] (${route.badge}): ${assessment.overallStatus.label}")
    assessment.warnings.forEach { sb.appendLine("  ! $it") }
    sb.appendLine("\nValidation (${issues.size} checks):")
    issues.forEach { issue ->
      sb.appendLine("  [${issue.severity}] ${issue.file}: ${issue.title}")
    }
    logArea.text = sb.toString()
  }

  private fun onExport() {
    val route = (routeBox.selectedItem as? ExportRoute) ?: ExportRoute.STANDARD_SKIN_PACK
    val pkg = BedrockPackExporter.buildExportPackage(project, route)
    val issues = PackageValidator.validateProjectAndPackage(project, pkg)
    if (issues.any { it.severity == ValidationSeverity.ERROR }) {
      onCheckCompatAndValidate()
      JOptionPane.showMessageDialog(this, "Validation reported ERROR items. Fix before exporting.", "Validation Error", JOptionPane.WARNING_MESSAGE)
      return
    }
    val chooser = JFileChooser().apply { selectedFile = File(pkg.fileName) }
    if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
    val zipBytes = BedrockPackExporter.writeZipBytes(pkg.files)
    chooser.selectedFile.writeBytes(zipBytes)
    refreshUi("Exported ${chooser.selectedFile.name} (${zipBytes.size} bytes, ${pkg.files.size} entries).")
  }

  private fun refreshUi(statusLine: String) {
    val convertedPreview = if (showConverted && project.convertedGeometry != null && project.bakedAtlasTexture != null) {
      BedrockConverter.bedrockGeometryToPreviewModel(project.convertedGeometry!!, project.bakedAtlasTexture!!)
    } else null
    viewport.model = convertedPreview ?: project.model
    val summary = buildString {
      appendLine(statusLine)
      appendLine()
      appendLine("Model: ${project.model.name}")
      appendLine("Parts: ${project.model.parts.size} | Tris: ${project.model.totalTriangles} | Bones: ${project.model.bones.size}")
      project.conversionReport?.let {
        appendLine("Converted Cuboids: ${it.outputCubes} | Hash: ${it.deterministicHash}")
      }
    }
    logArea.text = summary
  }

  private fun styledButton(label: String, onClick: () -> Unit) = JButton(label).apply {
    background = Color(0x23, 0x27, 0x3A)
    foreground = TEXT_MAIN
    isFocusPainted = false
    addActionListener { onClick() }
  }

  private fun styledLabel(text: String) = JLabel(text).apply {
    foreground = TEXT_MUTED
  }
}

fun main() {
  SwingUtilities.invokeLater {
    MineSkinDesktopWindow().isVisible = true
  }
}
