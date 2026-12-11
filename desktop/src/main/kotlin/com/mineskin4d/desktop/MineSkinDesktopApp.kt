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
import com.mineskin4d.core.importer.ZipArchiveImporter
import com.mineskin4d.core.importer.ZipImportResult
import com.mineskin4d.core.model.AnimationMode
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.CustomAnimationClip
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.Mat4
import com.mineskin4d.core.model.MinecraftDefaultAnimation
import com.mineskin4d.core.model.MinecraftPlatform
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.ProfilePreset
import com.mineskin4d.core.model.ProjectStatus
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.rigging.PosePreviewMode
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.scene.SceneNormalizer
import com.mineskin4d.core.segmentation.MeshSegmenter
import com.mineskin4d.core.texture.DecodedImage
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.validation.PackageValidator
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.Polygon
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
import javax.swing.JToggleButton
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private val BG_DARK = Color(0x0B, 0x0C, 0x12)
private val SURFACE = Color(0x15, 0x17, 0x22)
private val BORDER_COL = Color(0x2B, 0x30, 0x45)
private val TEXT_MAIN = Color(0xF3, 0xF4, 0xFA)
private val TEXT_MUTED = Color(0x9D, 0xA3, 0xBC)
private val ACCENT_VIOLET = Color(0x9D, 0x6C, 0xFF)
private val ACCENT_CYAN = Color(0x38, 0xBD, 0xF8)
private val ACCENT_LIME = Color(0xA3, 0xE6, 0x35)
private val ACCENT_GOLD = Color(0xFB, 0xBF, 0x24)

data class DesktopLoadedBundle(
  val model: ModelAsset,
  val restoredProject: SkinProject? = null,
  val importedAnimations: List<CustomAnimationClip> = emptyList(),
)

fun loadDesktopProjectBundle(file: File): DesktopLoadedBundle {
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
    lower.endsWith(".zip") || lower.endsWith(".mcpack") -> {
      when (val z = ZipArchiveImporter.importBytes(file.name, bytes, imageDecoder)) {
        is ZipImportResult.RestoredProject -> DesktopLoadedBundle(
          model = z.project.model,
          restoredProject = z.project,
          importedAnimations = z.project.customAnimations,
        )
        is ZipImportResult.ImportedModel -> DesktopLoadedBundle(
          model = z.model,
          importedAnimations = z.extractedAnimations,
        )
      }
    }
    lower.endsWith(".glb") || lower.endsWith(".gltf") -> {
      val res = GlbGltfImporter.importBytesWithAnimations(file.name, bytes, resolver, imageDecoder)
      DesktopLoadedBundle(model = res.model, importedAnimations = res.animations)
    }
    lower.endsWith(".obj") ->
      DesktopLoadedBundle(model = ObjMtlImporter.importBytes(file.name, bytes, resolver, imageDecoder))
    lower.endsWith(".bbmodel") ->
      DesktopLoadedBundle(model = BlockbenchImporter.importBytes(file.name, bytes))
    lower.endsWith(".json") ->
      DesktopLoadedBundle(model = BedrockGeometryImporter.importBytes(file.name, bytes))
    lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") -> {
      val decoded = imageDecoder.decode(bytes, file.name)
        ?: throw IllegalArgumentException("Could not decode image: ${file.name}")
      val tex = TextureAsset(
        id = "tex_${UUID.randomUUID().toString().take(8)}",
        name = file.name,
        width = decoded.width,
        height = decoded.height,
        argbPixels = decoded.argbPixels,
        sourceRelativePath = file.name,
        hasTransparency = decoded.hasTransparency,
      )
      DesktopLoadedBundle(model = StarterTemplates.createTexturedHumanoid(tex, slim = false, projectName = file.name.substringBeforeLast(".")))
    }
    else -> throw IllegalArgumentException("Unsupported format: ${file.name}")
  }
}

fun loadDesktopModelFile(file: File): ModelAsset = loadDesktopProjectBundle(file).model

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
  var project: SkinProject? = null
    set(value) {
      field = value
      repaint()
    }
  var selectedPartId: String? = null
    set(value) {
      field = value
      repaint()
    }
  var onPartSelected: ((String) -> Unit)? = null

  var showSolid: Boolean = true
    set(value) { field = value; repaint() }
  var showWireframe: Boolean = false
    set(value) { field = value; repaint() }
  var showUvOverlay: Boolean = false
    set(value) { field = value; repaint() }
  var showBones: Boolean = true
    set(value) { field = value; repaint() }
  var showBoundingBox: Boolean = false
    set(value) { field = value; repaint() }
  var showNormals: Boolean = false
    set(value) { field = value; repaint() }
  var showGridAndAxes: Boolean = true
    set(value) { field = value; repaint() }
  var orthographic: Boolean = false
    set(value) { field = value; repaint() }
  var poseMode: PosePreviewMode = PosePreviewMode.IDLE
    set(value) { field = value; repaint() }
  var animPlaying: Boolean = true
    set(value) {
      field = value
      if (value) animTimer.start() else animTimer.stop()
      repaint()
    }

  private var yawDeg = 35.0
  private var pitchDeg = -18.0
  private var zoom = 165.0
  private var panX = 0.0
  private var panY = 0.0
  private var targetCenter = Vec3(0f, 0.9f, 0f)
  private var lastX = 0
  private var lastY = 0
  private var pressX = 0
  private var pressY = 0
  private var animTimeSec = 0f

  private data class ProjectedPoint(val sx: Double, val sy: Double, val depth: Double, val camSpace: Vec3)
  private data class RenderTri(
    val partId: String,
    val x: IntArray,
    val y: IntArray,
    val avgDepth: Double,
    val fillColor: Color,
    val edgeColor: Color,
    val selected: Boolean,
    val p0: Vec3,
    val p1: Vec3,
    val p2: Vec3,
    val normal: Vec3,
  )

  private var lastRenderedTris: List<RenderTri> = emptyList()

  private val animTimer = Timer(33) {
    if (animPlaying) {
      animTimeSec += 0.033f
      repaint()
    }
  }

  init {
    background = BG_DARK
    preferredSize = Dimension(720, 560)
    animTimer.start()

    val mouse = object : MouseAdapter() {
      override fun mousePressed(e: MouseEvent) {
        lastX = e.x
        lastY = e.y
        pressX = e.x
        pressY = e.y
      }

      override fun mouseDragged(e: MouseEvent) {
        val dx = e.x - lastX
        val dy = e.y - lastY
        if (SwingUtilities.isRightMouseButton(e) || e.isShiftDown) {
          panX += dx
          panY += dy
        } else {
          yawDeg += dx * 0.6
          pitchDeg = (pitchDeg + dy * 0.6).coerceIn(-88.0, 88.0)
        }
        lastX = e.x
        lastY = e.y
        repaint()
      }

      override fun mouseClicked(e: MouseEvent) {
        if (abs(e.x - pressX) <= 4 && abs(e.y - pressY) <= 4) {
          // Pick topmost triangle under cursor
          val hit = lastRenderedTris.asReversed().firstOrNull { tri ->
            Polygon(tri.x, tri.y, 3).contains(e.x, e.y)
          }
          if (hit != null) {
            selectedPartId = hit.partId
            onPartSelected?.invoke(hit.partId)
            repaint()
          }
        }
      }

      override fun mouseWheelMoved(e: MouseWheelEvent) {
        val factor = if (e.preciseWheelRotation < 0) 1.12 else 0.89
        zoom = (zoom * factor).coerceIn(35.0, 820.0)
        repaint()
      }
    }
    addMouseListener(mouse)
    addMouseMotionListener(mouse)
    addMouseWheelListener(mouse)
  }

  fun resetCamera() {
    val b = model?.bounds
    targetCenter = if (b != null && b.isValid) b.center else Vec3(0f, 0.9f, 0f)
    yawDeg = 35.0
    pitchDeg = -18.0
    zoom = 165.0
    panX = 0.0
    panY = 0.0
    repaint()
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val g2 = g as Graphics2D
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

    val cx = width / 2.0 + panX
    val cy = height / 2.0 + panY

    if (showGridAndAxes) {
      g2.stroke = BasicStroke(1f)
      g2.color = Color(0x1E, 0x22, 0x33)
      for (i in -6..6) {
        val a = project(Vec3(i * 0.25f, 0f, -1.5f), cx, cy)
        val b = project(Vec3(i * 0.25f, 0f, 1.5f), cx, cy)
        g2.drawLine(a.sx.toInt(), a.sy.toInt(), b.sx.toInt(), b.sy.toInt())
        val c = project(Vec3(-1.5f, 0f, i * 0.25f), cx, cy)
        val d = project(Vec3(1.5f, 0f, i * 0.25f), cx, cy)
        g2.drawLine(c.sx.toInt(), c.sy.toInt(), d.sx.toInt(), d.sy.toInt())
      }
      // World Axes
      val o = project(Vec3.ZERO, cx, cy)
      val ax = project(Vec3(0.6f, 0f, 0f), cx, cy)
      val ay = project(Vec3(0f, 0.6f, 0f), cx, cy)
      val az = project(Vec3(0f, 0f, 0.6f), cx, cy)
      g2.stroke = BasicStroke(2f)
      g2.color = Color(0xEF, 0x44, 0x44)
      g2.drawLine(o.sx.toInt(), o.sy.toInt(), ax.sx.toInt(), ax.sy.toInt())
      g2.color = ACCENT_LIME
      g2.drawLine(o.sx.toInt(), o.sy.toInt(), ay.sx.toInt(), ay.sy.toInt())
      g2.color = ACCENT_CYAN
      g2.drawLine(o.sx.toInt(), o.sy.toInt(), az.sx.toInt(), az.sy.toInt())
    }

    val current = model ?: return
    val boneMats: Map<String, Mat4> = if (project != null) {
      RigEngine.evaluateProjectTransforms(project!!, animTimeSec, poseMode)
    } else {
      RigEngine.evaluatePoseTransforms(current.bones, poseMode, animTimeSec)
    }

    val matsById = current.materials.associateBy { it.id }
    val texById = current.textures.associateBy { it.id }
    val fallbackTex = current.textures.firstOrNull()

    val lightDir = Vec3(0.45f, 0.8f, 0.55f).normalized()
    val visibleParts = current.parts.filter { it.visible }
    val totalTris = visibleParts.sumOf { it.triangles.size }.coerceAtLeast(1)
    val stride = max(1, totalTris / 4200)

    val renderList = ArrayList<RenderTri>(min(totalTris, 5000))
    for ((pIdx, part) in visibleParts.withIndex()) {
      val m = part.assignedBoneId?.let { boneMats[it] } ?: Mat4.identity()
      val isSelected = part.id == selectedPartId
      val mat = part.materialId?.let { matsById[it] } ?: matsById.values.firstOrNull()
      val tex = mat?.textureId?.let { texById[it] } ?: fallbackTex
      val baseArgb = mat?.baseColorArgb ?: (if (pIdx % 2 == 0) 0xFF9D6CFF.toInt() else 0xFF38BDF8.toInt())

      val transformed = ArrayList<Vec3>(part.vertices.size)
      for (v in part.vertices) {
        transformed.add(m.transformPoint(v.position))
      }

      for (tIdx in part.triangles.indices step stride) {
        val tri = part.triangles[tIdx]
        val p0 = transformed.getOrNull(tri.i0) ?: continue
        val p1 = transformed.getOrNull(tri.i1) ?: continue
        val p2 = transformed.getOrNull(tri.i2) ?: continue
        val normal = (p1 - p0).cross(p2 - p0).normalized()

        val c0 = project(p0, cx, cy)
        val c1 = project(p1, cx, cy)
        val c2 = project(p2, cx, cy)
        val avgDepth = (c0.depth + c1.depth + c2.depth) / 3.0

        val ndl = abs(normal.dot(lightDir)).coerceIn(0.25f, 1.0f)
        val shade = 0.42f + 0.58f * ndl

        val uv0 = part.vertices[tri.i0].uv
        val uv1 = part.vertices[tri.i1].uv
        val uv2 = part.vertices[tri.i2].uv
        val cu = ((uv0.u + uv1.u + uv2.u) / 3f).coerceIn(0f, 1f)
        val cv = ((uv0.v + uv1.v + uv2.v) / 3f).coerceIn(0f, 1f)

        val rgb = if (showUvOverlay) {
          val uCol = (cu * 255f).toInt().coerceIn(0, 255)
          val vCol = (cv * 255f).toInt().coerceIn(0, 255)
          val checker = ((((cu * 16).toInt() + (cv * 16).toInt()) and 1) * 35)
          Color(
            min(255, ((uCol + checker) * shade).toInt()),
            min(255, ((vCol + checker) * shade).toInt()),
            min(255, (180 * shade).toInt()),
          )
        } else {
          val sampled = if (tex != null) sampleTex(tex, cu, cv) else baseArgb
          val r = (((sampled ushr 16) and 0xFF) * shade).toInt().coerceIn(0, 255)
          val gCh = (((sampled ushr 8) and 0xFF) * shade).toInt().coerceIn(0, 255)
          val b = ((sampled and 0xFF) * shade).toInt().coerceIn(0, 255)
          if (isSelected) {
            Color(
              min(255, (r * 0.72f + 163 * 0.28f).toInt()),
              min(255, (gCh * 0.72f + 230 * 0.28f).toInt()),
              min(255, (b * 0.72f + 53 * 0.28f).toInt()),
            )
          } else {
            Color(r, gCh, b)
          }
        }

        val wireCol = when {
          isSelected -> ACCENT_LIME
          showUvOverlay -> ACCENT_CYAN
          else -> if (pIdx % 2 == 0) ACCENT_VIOLET else ACCENT_CYAN
        }

        renderList.add(
          RenderTri(
            partId = part.id,
            x = intArrayOf(c0.sx.toInt(), c1.sx.toInt(), c2.sx.toInt()),
            y = intArrayOf(c0.sy.toInt(), c1.sy.toInt(), c2.sy.toInt()),
            avgDepth = avgDepth,
            fillColor = rgb,
            edgeColor = wireCol,
            selected = isSelected,
            p0 = p0,
            p1 = p1,
            p2 = p2,
            normal = normal,
          )
        )
      }
    }

    // Painter's algorithm sort: back to front
    renderList.sortBy { it.avgDepth }
    lastRenderedTris = renderList

    for (rt in renderList) {
      if (showSolid || showUvOverlay) {
        g2.color = rt.fillColor
        g2.fillPolygon(rt.x, rt.y, 3)
      }
      if (showWireframe || (!showSolid && !showUvOverlay) || rt.selected) {
        g2.stroke = BasicStroke(if (rt.selected && !showSolid) 1.5f else 1f)
        g2.color = if (showSolid && rt.selected) ACCENT_LIME.darker() else rt.edgeColor
        g2.drawPolygon(rt.x, rt.y, 3)
      }
      if (showNormals) {
        val mid = (rt.p0 + rt.p1 + rt.p2) / 3f
        val tip = mid + rt.normal * 0.08f
        val a = project(mid, cx, cy)
        val b = project(tip, cx, cy)
        g2.stroke = BasicStroke(1f)
        g2.color = ACCENT_GOLD
        g2.drawLine(a.sx.toInt(), a.sy.toInt(), b.sx.toInt(), b.sy.toInt())
      }
    }

    // Bounding Box overlay
    if (showBoundingBox && current.bounds.isValid) {
      val mn = current.bounds.min
      val mx = current.bounds.max
      val corners = arrayOf(
        Vec3(mn.x, mn.y, mn.z), Vec3(mx.x, mn.y, mn.z), Vec3(mx.x, mx.y, mn.z), Vec3(mn.x, mx.y, mn.z),
        Vec3(mn.x, mn.y, mx.z), Vec3(mx.x, mn.y, mx.z), Vec3(mx.x, mx.y, mx.z), Vec3(mn.x, mx.y, mx.z),
      ).map { project(it, cx, cy) }
      val edges = arrayOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 0,
        4 to 5, 5 to 6, 6 to 7, 7 to 4,
        0 to 4, 1 to 5, 2 to 6, 3 to 7,
      )
      g2.stroke = BasicStroke(1.3f)
      g2.color = Color(0xF5, 0x9E, 0x0B)
      edges.forEach { (i, j) ->
        g2.drawLine(corners[i].sx.toInt(), corners[i].sy.toInt(), corners[j].sx.toInt(), corners[j].sy.toInt())
      }
    }

    // Skeleton Bones overlay
    if (showBones && current.bones.isNotEmpty()) {
      val boneById = current.bones.associateBy { it.id }
      val worldPivots = current.bones.associate { bone ->
        val mat = boneMats[bone.id] ?: Mat4.identity()
        bone.id to project(mat.transformPoint(bone.pivot), cx, cy)
      }
      g2.stroke = BasicStroke(2.2f)
      current.bones.forEach { bone ->
        val childPt = worldPivots[bone.id] ?: return@forEach
        val parentPt = bone.parentId?.let { boneById[it] }?.let { worldPivots[it.id] }
        if (parentPt != null) {
          g2.color = ACCENT_GOLD
          g2.drawLine(parentPt.sx.toInt(), parentPt.sy.toInt(), childPt.sx.toInt(), childPt.sy.toInt())
        }
        g2.color = Color(0xFF, 0xE0, 0x66)
        g2.fillOval(childPt.sx.toInt() - 4, childPt.sy.toInt() - 4, 8, 8)
      }
    }

    // HUD hint
    g2.color = TEXT_MUTED
    g2.font = Font("SansSerif", Font.PLAIN, 11)
    val projLabel = if (orthographic) "ORTHO" else "PERSP"
    g2.drawString("LMB Orbit | RMB/Shift Pan | Wheel Zoom | Click Select | $projLabel", 12, height - 12)
  }

  private fun sampleTex(tex: TextureAsset, u: Float, v: Float): Int {
    val px = (u * (tex.width - 1)).toInt().coerceIn(0, tex.width - 1)
    val py = (v * (tex.height - 1)).toInt().coerceIn(0, tex.height - 1)
    val argb = tex.argbPixels[py * tex.width + px]
    return if (((argb ushr 24) and 0xFF) < 16) 0xFF8892B0.toInt() else argb
  }

  private fun project(v: Vec3, cx: Double, cy: Double): ProjectedPoint {
    val rel = v - targetCenter
    val yr = Math.toRadians(yawDeg)
    val pr = Math.toRadians(pitchDeg)
    val x1 = rel.x * cos(yr) + rel.z * sin(yr)
    val z1 = -rel.x * sin(yr) + rel.z * cos(yr)
    val y2 = rel.y * cos(pr) - z1 * sin(pr)
    val z2 = rel.y * sin(pr) + z1 * cos(pr)

    val scale = if (orthographic) {
      zoom
    } else {
      val camDist = 3.6
      val denom = (camDist - z2).coerceAtLeast(0.35)
      zoom * (camDist / denom)
    }
    return ProjectedPoint(
      sx = cx + x1 * scale,
      sy = cy - y2 * scale,
      depth = z2,
      camSpace = Vec3(x1.toFloat(), y2.toFloat(), z2.toFloat()),
    )
  }
}

class MineSkinDesktopWindow : JFrame("MineSkin 4D — Desktop Companion (Shared :core)") {
  private var project: SkinProject = createProject(StarterTemplates.createIronSentinelRigged())
  private var showConverted = false
  private val viewport = WireframeViewportPanel()
  private val logArea = JTextArea(12, 36)
  private val presetBox = JComboBox(ProfilePreset.entries.toTypedArray())
  private val routeBox = JComboBox(ExportRoute.entries.toTypedArray())
  private val poseBox = JComboBox(PosePreviewMode.entries.toTypedArray())
  private val versionField = JTextField("26.70", 12)
  private val selectedPartLabel = JLabel("Selected Part: (Click mesh in viewport)")

  init {
    defaultCloseOperation = EXIT_ON_CLOSE
    size = Dimension(1260, 780)
    layout = BorderLayout(10, 10)
    contentPane.background = BG_DARK

    presetBox.selectedItem = ProfilePreset.ENHANCED_4D
    poseBox.selectedItem = PosePreviewMode.IDLE
    selectedPartLabel.foreground = ACCENT_LIME
    logArea.isEditable = false
    logArea.background = SURFACE
    logArea.foreground = TEXT_MAIN
    logArea.font = Font("Monospaced", Font.PLAIN, 12)
    logArea.lineWrap = true
    logArea.wrapStyleWord = true

    viewport.onPartSelected = { partId ->
      val p = (viewport.model ?: project.model).parts.firstOrNull { it.id == partId }
      selectedPartLabel.text = if (p != null) "Selected: ${p.name} (${p.triangles.size} tris)" else "Selected: $partId"
    }

    val topBar = JPanel(FlowLayout(FlowLayout.LEFT, 6, 6)).apply {
      background = SURFACE
      border = BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_COL)
      add(styledButton("Import Model/Pack/PNG") { onImportFile() })
      add(styledButton("Load Mascot") {
        project = createProject(SceneNormalizer.normalizeToPlayerScale(StarterTemplates.createSingleMeshMascot()))
        showConverted = false
        viewport.resetCamera()
        refreshUi("Loaded unsegmented single-mesh mascot template.")
      })
      add(styledButton("Split Islands") { onSplitConnected() })
      add(styledButton("Auto-Rig") { onAutoRig() })
      add(styledButton("Convert") { onConvert() })
      add(styledButton("Orig/Conv") {
        showConverted = !showConverted
        refreshUi(if (showConverted) "Showing converted cuboid preview." else "Showing source mesh.")
      })
      add(styledToggle("Solid", true) { viewport.showSolid = it })
      add(styledToggle("Wire", false) { viewport.showWireframe = it })
      add(styledToggle("UV", false) { viewport.showUvOverlay = it })
      add(styledToggle("Bones", true) { viewport.showBones = it })
      add(styledToggle("Box", false) { viewport.showBoundingBox = it })
      add(styledToggle("Norm", false) { viewport.showNormals = it })
      add(styledToggle("Ortho", false) { viewport.orthographic = it })
      add(styledButton("Reset Cam") { viewport.resetCamera() })
    }

    val sidePanel = JPanel(BorderLayout(8, 8)).apply {
      background = SURFACE
      preferredSize = Dimension(380, 660)
      border = BorderFactory.createEmptyBorder(12, 12, 12, 12)

      val controls = JPanel(GridLayout(0, 1, 6, 6)).apply {
        background = SURFACE
        add(selectedPartLabel)
        add(styledLabel("Animation Preview Pose:"))
        add(poseBox.apply {
          addActionListener {
            val mode = (selectedItem as? PosePreviewMode) ?: PosePreviewMode.IDLE
            viewport.poseMode = mode
          }
        })
        add(styledToggle("Play Live Animation", true) { viewport.animPlaying = it })
        add(styledToggle("Custom 4D Track Mode", false) { custom ->
          val nextMode = if (custom) AnimationMode.CUSTOM else AnimationMode.MINECRAFT_DEFAULT
          var nextClips = project.customAnimations
          var nextActiveId = project.activeCustomAnimationId
          if (custom && nextClips.isEmpty()) {
            val c = RigEngine.autoGenerateCustomAnimationClip(project.model.bones)
            nextClips = listOf(c)
            nextActiveId = c.id
          }
          project = project.copy(animationMode = nextMode, customAnimations = nextClips, activeCustomAnimationId = nextActiveId)
          refreshUi("Switched animation mode to ${nextMode.label}.")
        })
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

    viewport.resetCamera()
    refreshUi("MineSkin 4D Desktop Companion ready (shared :core pipeline). Drag viewport to orbit; right-drag to pan; wheel to zoom; click part to select.")
  }

  private fun createProject(model: ModelAsset, animations: List<CustomAnimationClip> = emptyList()): SkinProject {
    val now = System.currentTimeMillis()
    return SkinProject(
      id = UUID.randomUUID().toString(),
      name = model.name.take(32),
      createdAtEpochMs = now,
      updatedAtEpochMs = now,
      model = SceneNormalizer.normalizeToPlayerScale(model),
      animationMode = if (animations.isNotEmpty()) AnimationMode.CUSTOM else AnimationMode.MINECRAFT_DEFAULT,
      defaultMinecraftAnim = MinecraftDefaultAnimation.IDLE,
      customAnimations = animations,
      activeCustomAnimationId = animations.firstOrNull()?.id,
    )
  }

  private fun onImportFile() {
    val chooser = JFileChooser().apply {
      fileFilter = FileNameExtensionFilter(
        "3D Models, Packs & Skins (*.glb, *.gltf, *.obj, *.bbmodel, *.json, *.zip, *.mcpack, *.png, *.jpg)",
        "glb", "gltf", "obj", "bbmodel", "json", "zip", "mcpack", "png", "jpg", "jpeg", "webp",
      )
    }
    if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
    runCatching { loadDesktopProjectBundle(chooser.selectedFile) }
      .onSuccess { bundle ->
        project = bundle.restoredProject ?: createProject(bundle.model, bundle.importedAnimations)
        showConverted = false
        viewport.selectedPartId = project.model.parts.firstOrNull()?.id
        viewport.resetCamera()
        val note = if (bundle.restoredProject != null) "Restored full MineSkin project bundle" else "Imported ${project.model.sourceFileName}"
        refreshUi("$note: ${project.model.parts.size} parts, ${project.model.totalTriangles} tris, ${project.model.bones.size} bones.")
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
    viewport.project = project
    viewport.model = convertedPreview ?: project.model
    val summary = buildString {
      appendLine(statusLine)
      appendLine()
      appendLine("Model: ${project.model.name}")
      appendLine("Parts: ${project.model.parts.size} | Tris: ${project.model.totalTriangles} | Bones: ${project.model.bones.size}")
      if (project.customAnimations.isNotEmpty()) {
        appendLine("Animations: ${project.customAnimations.size} clip(s) (${project.animationMode.label})")
      }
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

  private fun styledToggle(label: String, initial: Boolean, onChange: (Boolean) -> Unit) = JToggleButton(label, initial).apply {
    background = Color(0x23, 0x27, 0x3A)
    foreground = TEXT_MAIN
    isFocusPainted = false
    addActionListener { onChange(isSelected) }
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
