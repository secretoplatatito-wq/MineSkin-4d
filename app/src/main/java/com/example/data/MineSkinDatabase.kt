package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.mineskin4d.core.model.BedrockTestReport
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.MinecraftPlatform
import com.mineskin4d.core.model.ProfilePreset
import com.mineskin4d.core.model.ProjectSerializer
import com.mineskin4d.core.model.ProjectStatus
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.SourceFormat
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.texture.TextureAtlasBaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

@Entity(tableName = "projects")
data class ProjectMetaEntity(
  @PrimaryKey val id: String,
  val name: String,
  val sourceFormat: String,
  val sourceFileName: String,
  val status: String,
  val archived: Boolean,
  val partCount: Int,
  val triangleCount: Int,
  val boneCount: Int,
  val textureCount: Int,
  val convertedCubes: Int,
  val presetName: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(tableName = "test_reports")
data class TestReportEntity(
  @PrimaryKey val id: String,
  val recordedAtEpochMs: Long,
  val bedrockVersionInput: String,
  val normalizedVersion: String,
  val platform: String,
  val route: String,
  val profilePreset: String,
  val renderResult: String,
  val animationResult: String,
  val heldItemResult: String,
  val transparencyResult: String,
  val notesOrErrorLog: String,
)

@Dao
interface ProjectMetaDao {
  @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC")
  fun observeAll(): Flow<List<ProjectMetaEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: ProjectMetaEntity)

  @Query("DELETE FROM projects WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface TestReportDao {
  @Query("SELECT * FROM test_reports ORDER BY recordedAtEpochMs DESC")
  fun observeAll(): Flow<List<TestReportEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: TestReportEntity)

  @Query("DELETE FROM test_reports WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Database(
  entities = [ProjectMetaEntity::class, TestReportEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class MineSkinDatabase : RoomDatabase() {
  abstract fun projectDao(): ProjectMetaDao
  abstract fun testReportDao(): TestReportDao

  companion object {
    @Volatile private var instance: MineSkinDatabase? = null

    fun get(context: Context): MineSkinDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          MineSkinDatabase::class.java,
          "mineskin4d.db",
        ).build().also { instance = it }
      }
  }
}

/**
 * Atomic local project repository storing metadata in Room and full scene payloads
 * in app-scoped storage (`filesDir/projects/<id>/project.json`) with `.tmp`/`.bak`
 * crash recovery so interrupted writes never corrupt the previous saved project.
 */
class ProjectRepository(
  private val context: Context,
  private val db: MineSkinDatabase,
) {
  private val projectsRoot: File
    get() = File(context.filesDir, "projects").apply { mkdirs() }

  fun observeProjects(): Flow<List<ProjectMetaEntity>> = db.projectDao().observeAll()

  fun observeTestReports(): Flow<List<BedrockTestReport>> =
    db.testReportDao().observeAll().map { list ->
      list.map { e ->
        BedrockTestReport(
          id = e.id,
          recordedAtEpochMs = e.recordedAtEpochMs,
          bedrockVersionInput = e.bedrockVersionInput,
          normalizedVersion = e.normalizedVersion,
          platform = runCatching { MinecraftPlatform.valueOf(e.platform) }.getOrDefault(MinecraftPlatform.ANDROID),
          route = runCatching { ExportRoute.valueOf(e.route) }.getOrDefault(ExportRoute.STANDARD_SKIN_PACK),
          profilePreset = runCatching { ProfilePreset.valueOf(e.profilePreset) }.getOrDefault(ProfilePreset.ENHANCED_4D),
          renderResult = e.renderResult,
          animationResult = e.animationResult,
          heldItemResult = e.heldItemResult,
          transparencyResult = e.transparencyResult,
          notesOrErrorLog = e.notesOrErrorLog,
        )
      }
    }

  suspend fun saveProject(
    project: SkinProject,
    sourceFiles: Map<String, ByteArray> = emptyMap(),
  ) = withContext(Dispatchers.IO) {
    val dir = File(projectsRoot, project.id).apply { mkdirs() }
    val target = File(dir, "project.json")
    val tmp = File(dir, "project.json.tmp")
    val bak = File(dir, "project.json.bak")

    val json = ProjectSerializer.toJson(project)
    tmp.writeText(json, Charsets.UTF_8)
    if (target.exists()) {
      target.copyTo(bak, overwrite = true)
    }
    if (!tmp.renameTo(target)) {
      tmp.copyTo(target, overwrite = true)
      tmp.delete()
    }

    if (sourceFiles.isNotEmpty()) {
      val srcDir = File(dir, "source").apply { mkdirs() }
      for ((name, bytes) in sourceFiles) {
        val safeName = name.substringAfterLast('/').substringAfterLast('\\').replace("..", "")
        if (safeName.isNotBlank()) {
          File(srcDir, safeName).writeBytes(bytes)
        }
      }
    }

    runCatching {
      val thumbSize = 128
      val thumbPixels = TextureAtlasBaker.renderModelThumbnail(project.model, thumbSize)
      val thumbPng = PngCodec.encodeRgba(thumbSize, thumbSize, thumbPixels)
      File(dir, "thumbnail.png").writeBytes(thumbPng)
    }

    val meta = ProjectMetaEntity(
      id = project.id,
      name = project.name,
      sourceFormat = project.model.sourceFormat.name,
      sourceFileName = project.model.sourceFileName,
      status = if (project.archived) ProjectStatus.ARCHIVED.name else project.status.name,
      archived = project.archived,
      partCount = project.model.parts.size,
      triangleCount = project.model.totalTriangles,
      boneCount = project.model.bones.size,
      textureCount = project.model.textures.size,
      convertedCubes = project.convertedGeometry?.totalCubes ?: 0,
      presetName = project.conversionProfile.preset.name,
      createdAtEpochMs = project.createdAtEpochMs,
      updatedAtEpochMs = project.updatedAtEpochMs,
    )
    db.projectDao().upsert(meta)
  }

  suspend fun loadProject(projectId: String): SkinProject? = withContext(Dispatchers.IO) {
    val dir = File(projectsRoot, projectId)
    val main = File(dir, "project.json")
    val bak = File(dir, "project.json.bak")
    val loaded = runCatching {
      if (main.exists()) ProjectSerializer.fromJson(main.readText(Charsets.UTF_8)) else null
    }.getOrNull()
    loaded ?: runCatching {
      if (bak.exists()) ProjectSerializer.fromJson(bak.readText(Charsets.UTF_8)) else null
    }.getOrNull()
  }

  suspend fun loadPreservedSourceFiles(projectId: String): List<Pair<String, ByteArray>> = withContext(Dispatchers.IO) {
    val srcDir = File(projectsRoot, "$projectId/source")
    if (!srcDir.exists()) return@withContext emptyList()
    srcDir.listFiles()?.filter { it.isFile }?.map { it.name to it.readBytes() }.orEmpty()
  }

  fun getThumbnailFile(projectId: String): File = File(File(projectsRoot, projectId), "thumbnail.png")

  suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
    db.projectDao().deleteById(projectId)
    File(projectsRoot, projectId).deleteRecursively()
  }

  suspend fun saveTestReport(report: BedrockTestReport) {
    db.testReportDao().insert(
      TestReportEntity(
        id = report.id,
        recordedAtEpochMs = report.recordedAtEpochMs,
        bedrockVersionInput = report.bedrockVersionInput,
        normalizedVersion = report.normalizedVersion,
        platform = report.platform.name,
        route = report.route.name,
        profilePreset = report.profilePreset.name,
        renderResult = report.renderResult,
        animationResult = report.animationResult,
        heldItemResult = report.heldItemResult,
        transparencyResult = report.transparencyResult,
        notesOrErrorLog = report.notesOrErrorLog,
      )
    )
  }

  suspend fun hasCrashBackup(projectId: String): Boolean = withContext(Dispatchers.IO) {
    val dir = File(projectsRoot, projectId)
    File(dir, "project.json.tmp").exists() || File(dir, "project.json.bak").exists()
  }

  suspend fun clearAllLocalProjects() = withContext(Dispatchers.IO) {
    projectsRoot.listFiles()?.forEach { it.deleteRecursively() }
    db.clearAllTables()
  }
}
