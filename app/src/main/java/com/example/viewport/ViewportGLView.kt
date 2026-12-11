package com.example.viewport

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.mineskin4d.core.model.Mat4
import com.mineskin4d.core.model.MeshPart
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.rigging.PosePreviewMode
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.segmentation.CutPlane
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class CameraPreset {
  ISOMETRIC, FRONT, SIDE, TOP
}

enum class SelectionToolMode {
  ORBIT_PICK_PART,
  PAN_CAMERA,
  BRUSH_FACES,
  FLOOD_REGION,
}

data class ViewportDisplayOptions(
  val showGrid: Boolean = true,
  val showAxes: Boolean = true,
  val showWireframe: Boolean = false,
  val showBoundingBox: Boolean = false,
  val showNormals: Boolean = false,
  val showTextures: Boolean = true,
  val showUvOverlay: Boolean = false,
  val showBones: Boolean = true,
  val showParticles: Boolean = true,
  val animationPlaying: Boolean = true,
  val animationSpeed: Float = 1.0f,
  val manualAnimTimeSec: Float? = null,
  val orthographic: Boolean = false,
  val poseMode: PosePreviewMode = PosePreviewMode.REST,
  val cutPlanePreview: CutPlane? = null,
)

class ViewportController {
  var yawDeg: Float = 38f
  var pitchDeg: Float = 22f
  var distance: Float = 3.2f
  var targetX: Float = 0f
  var targetY: Float = 0.9f
  var targetZ: Float = 0f

  fun applyPreset(preset: CameraPreset, model: ModelAsset?) {
    val b = model?.bounds
    if (b != null && b.isValid) {
      targetX = b.center.x
      targetY = b.center.y
      targetZ = b.center.z
      val diag = b.size.length().coerceIn(0.8f, 12f)
      distance = diag * 1.55f
    } else {
      targetX = 0f; targetY = 0.9f; targetZ = 0f; distance = 3.2f
    }
    when (preset) {
      CameraPreset.ISOMETRIC -> { yawDeg = 38f; pitchDeg = 24f }
      CameraPreset.FRONT -> { yawDeg = 0f; pitchDeg = 5f }
      CameraPreset.SIDE -> { yawDeg = 90f; pitchDeg = 5f }
      CameraPreset.TOP -> { yawDeg = 0f; pitchDeg = 86f }
    }
  }
}

@Composable
fun MineSkinViewport3D(
  model: ModelAsset?,
  project: SkinProject? = null,
  selectedPartId: String?,
  selectedTriangles: Set<Int>,
  displayOptions: ViewportDisplayOptions,
  toolMode: SelectionToolMode,
  controller: ViewportController,
  onPartSelected: (String) -> Unit,
  onTrianglesPicked: (partId: String, triangleIndices: Set<Int>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val rendererHolder = remember { arrayOfNulls<MineSkinGLRenderer>(1) }

  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      MineSkinGLSurfaceView(
        context = ctx,
        controller = controller,
        onTapRay = { nx, ny ->
          rendererHolder[0]?.pickAtNormalizedScreen(nx, ny, toolMode, onPartSelected, onTrianglesPicked)
        },
        onBrushRay = { nx, ny ->
          rendererHolder[0]?.pickAtNormalizedScreen(nx, ny, SelectionToolMode.BRUSH_FACES, onPartSelected, onTrianglesPicked)
        },
      ).also { view ->
        rendererHolder[0] = view.glRenderer
      }
    },
    update = { view ->
      view.toolMode = toolMode
      view.glRenderer.updateScene(
        model = model,
        project = project,
        selectedPartId = selectedPartId,
        selectedTriangles = selectedTriangles,
        options = displayOptions,
      )
      view.requestRender()
    },
  )
}

private class MineSkinGLSurfaceView(
  context: Context,
  private val controller: ViewportController,
  private val onTapRay: (Float, Float) -> Unit,
  private val onBrushRay: (Float, Float) -> Unit,
) : GLSurfaceView(context) {
  val glRenderer = MineSkinGLRenderer(controller)
  var toolMode: SelectionToolMode = SelectionToolMode.ORBIT_PICK_PART

  private var prevX = 0f
  private var prevY = 0f
  private var prevSpan = 0f
  private var movedDistance = 0f
  private var isMultiTouch = false

  init {
    setEGLContextClientVersion(2)
    setRenderer(glRenderer)
    renderMode = RENDERMODE_CONTINUOUSLY
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        prevX = event.x
        prevY = event.y
        movedDistance = 0f
        isMultiTouch = false
        if (toolMode == SelectionToolMode.BRUSH_FACES && width > 0 && height > 0) {
          onBrushRay((2f * event.x / width) - 1f, 1f - (2f * event.y / height))
        }
        return true
      }
      MotionEvent.ACTION_POINTER_DOWN -> {
        isMultiTouch = true
        prevSpan = fingerSpan(event)
        prevX = (event.getX(0) + event.getX(1)) * 0.5f
        prevY = (event.getY(0) + event.getY(1)) * 0.5f
        return true
      }
      MotionEvent.ACTION_MOVE -> {
        if (event.pointerCount >= 2) {
          val span = fingerSpan(event)
          if (prevSpan > 1f) {
            val scale = prevSpan / span.coerceAtLeast(1f)
            controller.distance = (controller.distance * scale).coerceIn(0.6f, 20f)
          }
          prevSpan = span
          val cx = (event.getX(0) + event.getX(1)) * 0.5f
          val cy = (event.getY(0) + event.getY(1)) * 0.5f
          panCamera(cx - prevX, cy - prevY)
          prevX = cx
          prevY = cy
        } else if (!isMultiTouch) {
          val dx = event.x - prevX
          val dy = event.y - prevY
          movedDistance += abs(dx) + abs(dy)
          prevX = event.x
          prevY = event.y

          when (toolMode) {
            SelectionToolMode.BRUSH_FACES -> {
              if (width > 0 && height > 0) {
                onBrushRay((2f * event.x / width) - 1f, 1f - (2f * event.y / height))
              }
            }
            SelectionToolMode.PAN_CAMERA -> panCamera(dx, dy)
            SelectionToolMode.ORBIT_PICK_PART, SelectionToolMode.FLOOD_REGION -> {
              controller.yawDeg = (controller.yawDeg - dx * 0.45f) % 360f
              controller.pitchDeg = (controller.pitchDeg + dy * 0.45f).coerceIn(-85f, 88f)
            }
          }
        }
        return true
      }
      MotionEvent.ACTION_UP -> {
        if (!isMultiTouch && movedDistance < 18f && width > 0 && height > 0) {
          val nx = (2f * event.x / width) - 1f
          val ny = 1f - (2f * event.y / height)
          onTapRay(nx, ny)
        }
        return true
      }
    }
    return super.onTouchEvent(event)
  }

  private fun panCamera(dx: Float, dy: Float) {
    val yawRad = Math.toRadians(controller.yawDeg.toDouble())
    val rightX = cos(yawRad).toFloat()
    val rightZ = -sin(yawRad).toFloat()
    val speed = controller.distance * 0.0018f
    controller.targetX -= rightX * dx * speed
    controller.targetZ -= rightZ * dx * speed
    controller.targetY += dy * speed
  }

  private fun fingerSpan(e: MotionEvent): Float {
    val dx = e.getX(0) - e.getX(1)
    val dy = e.getY(0) - e.getY(1)
    return sqrt(dx * dx + dy * dy)
  }
}

class MineSkinGLRenderer(
  private val controller: ViewportController,
) : GLSurfaceView.Renderer {

  @Volatile private var sceneModel: ModelAsset? = null
  @Volatile private var sceneProject: SkinProject? = null
  @Volatile private var selectedPartId: String? = null
  @Volatile private var selectedTriangles: Set<Int> = emptySet()
  @Volatile private var options: ViewportDisplayOptions = ViewportDisplayOptions()
  @Volatile private var texturesDirty = true

  private var program = 0
  private var posLoc = 0
  private var normLoc = 0
  private var uvLoc = 0
  private var mvpLoc = 0
  private var modelLoc = 0
  private var colorLoc = 0
  private var useTexLoc = 0
  private var texLoc = 0
  private var lightEnabledLoc = 0
  private var uvModeLoc = 0

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val invVpMatrix = FloatArray(16)
  private val startTimeNs = System.nanoTime()
  private var pausedAnimTimeSec = 0f

  private val glTextureIds = HashMap<String, Int>()
  private var gridBuffer: FloatBuffer? = null
  private var gridVertexCount = 0
  private var axesBuffer: FloatBuffer? = null

  fun updateScene(
    model: ModelAsset?,
    project: SkinProject? = null,
    selectedPartId: String?,
    selectedTriangles: Set<Int>,
    options: ViewportDisplayOptions,
  ) {
    if (this.sceneModel?.id != model?.id || this.sceneModel?.textures != model?.textures) {
      texturesDirty = true
    }
    this.sceneModel = model
    this.sceneProject = project
    this.selectedPartId = selectedPartId
    this.selectedTriangles = selectedTriangles
    this.options = options
  }

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glClearColor(0.043f, 0.047f, 0.071f, 1.0f)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

    val vShader = """
      uniform mat4 uMvp;
      uniform mat4 uModel;
      attribute vec3 aPos;
      attribute vec3 aNormal;
      attribute vec2 aUv;
      varying vec3 vNormal;
      varying vec2 vUv;
      void main() {
        vNormal = normalize((uModel * vec4(aNormal, 0.0)).xyz);
        vUv = aUv;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """.trimIndent()

    val fShader = """
      precision mediump float;
      uniform vec4 uColor;
      uniform float uUseTex;
      uniform float uLightEnabled;
      uniform float uUvMode;
      uniform sampler2D uTex;
      varying vec3 vNormal;
      varying vec2 vUv;
      void main() {
        vec4 base = uColor;
        if (uUvMode > 0.5) {
          float fu = fract(vUv.x);
          float fv = fract(vUv.y);
          float gridU = step(0.92, fract(vUv.x * 16.0));
          float gridV = step(0.92, fract(vUv.y * 16.0));
          float checker = mod(floor(vUv.x * 8.0) + floor(vUv.y * 8.0), 2.0);
          vec3 uvCol = mix(vec3(fu, fv, 0.35), vec3(0.95, 0.98, 1.0), max(gridU, gridV) * 0.65);
          uvCol *= (0.82 + checker * 0.18);
          base = vec4(uvCol, 1.0);
        } else if (uUseTex > 0.5) {
          vec4 texCol = texture2D(uTex, vUv);
          if (texCol.a < 0.05) discard;
          base = texCol * uColor;
        }
        if (uLightEnabled > 0.5) {
          vec3 lightDir = normalize(vec3(0.45, 0.85, 0.55));
          vec3 rimDir = normalize(vec3(-0.6, 0.3, -0.7));
          float diff = max(dot(normalize(vNormal), lightDir), 0.0) * 0.65;
          float rim = max(dot(normalize(vNormal), rimDir), 0.0) * 0.22;
          float shade = clamp(0.35 + diff + rim, 0.25, 1.15);
          gl_FragColor = vec4(base.rgb * shade, base.a);
        } else {
          gl_FragColor = base;
        }
      }
    """.trimIndent()

    program = linkProgram(vShader, fShader)
    posLoc = GLES20.glGetAttribLocation(program, "aPos")
    normLoc = GLES20.glGetAttribLocation(program, "aNormal")
    uvLoc = GLES20.glGetAttribLocation(program, "aUv")
    mvpLoc = GLES20.glGetUniformLocation(program, "uMvp")
    modelLoc = GLES20.glGetUniformLocation(program, "uModel")
    colorLoc = GLES20.glGetUniformLocation(program, "uColor")
    useTexLoc = GLES20.glGetUniformLocation(program, "uUseTex")
    texLoc = GLES20.glGetUniformLocation(program, "uTex")
    lightEnabledLoc = GLES20.glGetUniformLocation(program, "uLightEnabled")
    uvModeLoc = GLES20.glGetUniformLocation(program, "uUvMode")

    buildGridAndAxes()
    texturesDirty = true
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES20.glViewport(0, 0, width, height)
    val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
    if (options.orthographic) {
      val halfH = controller.distance * 0.45f
      val halfW = halfH * aspect
      Matrix.orthoM(projMatrix, 0, -halfW, halfW, -halfH, halfH, 0.05f, 100f)
    } else {
      Matrix.perspectiveM(projMatrix, 0, 45f, aspect, 0.05f, 100f)
    }
  }

  override fun onDrawFrame(gl: GL10?) {
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
    if (program == 0) return
    GLES20.glUseProgram(program)

    // Recompute projection dynamically when orthographic toggle or zoom changes
    val vp = IntArray(4)
    GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, vp, 0)
    val aspect = vp[2].toFloat() / vp[3].coerceAtLeast(1).toFloat()
    if (options.orthographic) {
      val halfH = controller.distance * 0.42f
      val halfW = halfH * aspect
      Matrix.orthoM(projMatrix, 0, -halfW, halfW, -halfH, halfH, 0.05f, 100f)
    } else {
      Matrix.perspectiveM(projMatrix, 0, 45f, aspect, 0.05f, 100f)
    }

    val yawRad = Math.toRadians(controller.yawDeg.toDouble())
    val pitchRad = Math.toRadians(controller.pitchDeg.toDouble())
    val eyeX = controller.targetX + (controller.distance * cos(pitchRad) * sin(yawRad)).toFloat()
    val eyeY = controller.targetY + (controller.distance * sin(pitchRad)).toFloat()
    val eyeZ = controller.targetZ + (controller.distance * cos(pitchRad) * cos(yawRad)).toFloat()

    Matrix.setLookAtM(
      viewMatrix, 0,
      eyeX, eyeY, eyeZ,
      controller.targetX, controller.targetY, controller.targetZ,
      0f, 1f, 0f,
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)

    val model = sceneModel
    if (texturesDirty && model != null) {
      uploadTextures(model)
      texturesDirty = false
    }

    val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    if (options.showGrid) drawLines(gridBuffer, gridVertexCount, identity, 0.16f, 0.19f, 0.29f, 0.7f)
    if (options.showAxes) drawAxes(identity)

    if (model != null) {
      val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000f) * options.animationSpeed
      val tSec = when {
        options.animationPlaying -> {
          pausedAnimTimeSec = elapsedSec
          elapsedSec
        }
        options.manualAnimTimeSec != null -> options.manualAnimTimeSec!!
        else -> pausedAnimTimeSec
      }
      val proj = sceneProject
      val boneTransforms = if (model.bones.isNotEmpty()) {
        if (proj != null) {
          val projMats = RigEngine.evaluateProjectTransforms(proj, tSec, options.poseMode)
          if (model.id == proj.model.id) {
            projMats
          } else {
            // Map project bone transforms by bone name when rendering converted preview geometry
            val byName = proj.model.bones.associate { it.name to projMats[it.id] }
            val fallback = RigEngine.evaluatePoseTransforms(model.bones, options.poseMode, tSec)
            model.bones.associate { b -> b.id to (byName[b.name] ?: fallback[b.id] ?: Mat4.identity()) }
          }
        } else {
          RigEngine.evaluatePoseTransforms(model.bones, options.poseMode, tSec)
        }
      } else emptyMap()

      for (part in model.parts) {
        if (!part.visible) continue
        val boneMat = part.assignedBoneId?.let { boneTransforms[it] } ?: Mat4.identity()
        drawMeshPart(model, part, boneMat.values)
      }

      if (options.showBoundingBox) {
        val b = model.bounds
        drawWireBox(b.min, b.max, identity, 0.22f, 0.74f, 0.97f, 0.85f)
      }

      if (options.showBones && model.bones.isNotEmpty()) {
        drawBonesOverlay(model, boneTransforms)
      }

      if (options.showParticles && proj != null && proj.particleAttachments.any { it.enabled }) {
        drawParticlesOverlay(model, proj, boneTransforms, tSec, identity)
      }

      options.cutPlanePreview?.let { cp ->
        drawCutPlaneQuad(cp, identity)
      }
    }
  }

  private fun drawMeshPart(model: ModelAsset, part: MeshPart, modelMat: FloatArray) {
    if (part.triangles.isEmpty()) return
    val mvp = FloatArray(16)
    Matrix.multiplyMM(mvp, 0, vpMatrix, 0, modelMat, 0)

    val isSelectedPart = part.id == selectedPartId
    val mat = model.materials.firstOrNull { it.id == part.materialId }
    val texId = mat?.textureId?.let { glTextureIds[it] }

    val floatsPerVert = 8
    val triCount = part.triangles.size
    val data = FloatArray(triCount * 3 * floatsPerVert)
    var p = 0
    for (tri in part.triangles) {
      val vs = arrayOf(part.vertices[tri.i0], part.vertices[tri.i1], part.vertices[tri.i2])
      for (v in vs) {
        data[p++] = v.position.x
        data[p++] = v.position.y
        data[p++] = v.position.z
        data[p++] = v.normal.x
        data[p++] = v.normal.y
        data[p++] = v.normal.z
        data[p++] = v.uv.u
        data[p++] = v.uv.v
      }
    }
    val buf = toFloatBuffer(data)

    GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
    GLES20.glUniformMatrix4fv(modelLoc, 1, false, modelMat, 0)
    GLES20.glUniform1f(lightEnabledLoc, 1f)
    GLES20.glUniform1f(uvModeLoc, if (options.showUvOverlay) 1f else 0f)

    if (!options.showUvOverlay && options.showTextures && texId != null) {
      GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
      GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
      GLES20.glUniform1i(texLoc, 0)
      GLES20.glUniform1f(useTexLoc, 1f)
      if (isSelectedPart) {
        GLES20.glUniform4f(colorLoc, 1.0f, 0.92f, 1.0f, 1.0f)
      } else {
        GLES20.glUniform4f(colorLoc, 1f, 1f, 1f, 1f)
      }
    } else {
      GLES20.glUniform1f(useTexLoc, 0f)
      val argb = if (mat != null && mat.textureId == null) mat.baseColorArgb else part.previewTintArgb
      val r = ((argb ushr 16) and 0xFF) / 255f
      val g = ((argb ushr 8) and 0xFF) / 255f
      val b = (argb and 0xFF) / 255f
      if (isSelectedPart) {
        GLES20.glUniform4f(colorLoc, (r * 0.7f + 0.3f), (g * 0.7f + 0.15f), 1.0f, 1f)
      } else {
        GLES20.glUniform4f(colorLoc, r, g, b, 1f)
      }
    }

    bindVertexBuffer(buf, floatsPerVert)
    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, triCount * 3)

    // Highlight selected faces in bright lime/magenta overlay
    if (isSelectedPart && selectedTriangles.isNotEmpty()) {
      val selList = selectedTriangles.filter { it in part.triangles.indices }
      if (selList.isNotEmpty()) {
        val selData = FloatArray(selList.size * 3 * floatsPerVert)
        var sp = 0
        for (tIdx in selList) {
          val tri = part.triangles[tIdx]
          for (vi in intArrayOf(tri.i0, tri.i1, tri.i2)) {
            val v = part.vertices[vi]
            selData[sp++] = v.position.x + v.normal.x * 0.004f
            selData[sp++] = v.position.y + v.normal.y * 0.004f
            selData[sp++] = v.position.z + v.normal.z * 0.004f
            selData[sp++] = v.normal.x
            selData[sp++] = v.normal.y
            selData[sp++] = v.normal.z
            selData[sp++] = 0f
            selData[sp++] = 0f
          }
        }
        val selBuf = toFloatBuffer(selData)
        GLES20.glUniform1f(uvModeLoc, 0f)
        GLES20.glUniform1f(useTexLoc, 0f)
        GLES20.glUniform1f(lightEnabledLoc, 0f)
        GLES20.glUniform4f(colorLoc, 0.64f, 0.90f, 0.21f, 0.58f)
        bindVertexBuffer(selBuf, floatsPerVert)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, selList.size * 3)
      }
    }

    // Wireframe overlay
    if (options.showWireframe || isSelectedPart) {
      val lineData = FloatArray(triCount * 6 * floatsPerVert)
      var lp = 0
      for (tri in part.triangles) {
        val pairs = arrayOf(
          part.vertices[tri.i0] to part.vertices[tri.i1],
          part.vertices[tri.i1] to part.vertices[tri.i2],
          part.vertices[tri.i2] to part.vertices[tri.i0],
        )
        for ((a, b) in pairs) {
          for (v in arrayOf(a, b)) {
            lineData[lp++] = v.position.x + v.normal.x * 0.002f
            lineData[lp++] = v.position.y + v.normal.y * 0.002f
            lineData[lp++] = v.position.z + v.normal.z * 0.002f
            lineData[lp++] = 0f; lineData[lp++] = 1f; lineData[lp++] = 0f; lineData[lp++] = 0f; lineData[lp++] = 0f
          }
        }
      }
      val lineBuf = toFloatBuffer(lineData)
      GLES20.glUniform1f(uvModeLoc, 0f)
      GLES20.glUniform1f(useTexLoc, 0f)
      GLES20.glUniform1f(lightEnabledLoc, 0f)
      if (isSelectedPart) {
        GLES20.glUniform4f(colorLoc, 0.62f, 0.42f, 1.0f, 0.72f)
      } else {
        GLES20.glUniform4f(colorLoc, 0.22f, 0.74f, 0.97f, 0.35f)
      }
      bindVertexBuffer(lineBuf, floatsPerVert)
      GLES20.glDrawArrays(GLES20.GL_LINES, 0, triCount * 6)
    }

    // Normals visualization
    if (options.showNormals) {
      val normData = FloatArray(part.vertices.size * 2 * floatsPerVert)
      var np = 0
      for (v in part.vertices) {
        val tip = v.position + v.normal * 0.08f
        normData[np++] = v.position.x; normData[np++] = v.position.y; normData[np++] = v.position.z
        normData[np++] = 0f; normData[np++] = 1f; normData[np++] = 0f; normData[np++] = 0f; normData[np++] = 0f
        normData[np++] = tip.x; normData[np++] = tip.y; normData[np++] = tip.z
        normData[np++] = 0f; normData[np++] = 1f; normData[np++] = 0f; normData[np++] = 0f; normData[np++] = 0f
      }
      drawLines(toFloatBuffer(normData), part.vertices.size * 2, modelMat, 0.98f, 0.75f, 0.14f, 0.85f)
    }
  }

  private fun drawBonesOverlay(model: ModelAsset, boneTransforms: Map<String, Mat4>) {
    GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    val byId = model.bones.associateBy { it.id }
    val linePts = mutableListOf<Float>()
    for (bone in model.bones) {
      val bMat = boneTransforms[bone.id] ?: Mat4.identity()
      val worldPivot = bMat.transformPoint(bone.pivot)
      val parent = bone.parentId?.let { byId[it] }
      if (parent != null) {
        val pMat = boneTransforms[parent.id] ?: Mat4.identity()
        val pPivot = pMat.transformPoint(parent.pivot)
        appendLineFloats(linePts, pPivot, worldPivot)
      }
      // Small 3-axis cross at joint pivot
      val r = 0.045f
      appendLineFloats(linePts, worldPivot - Vec3(r, 0f, 0f), worldPivot + Vec3(r, 0f, 0f))
      appendLineFloats(linePts, worldPivot - Vec3(0f, r, 0f), worldPivot + Vec3(0f, r, 0f))
      appendLineFloats(linePts, worldPivot - Vec3(0f, 0f, r), worldPivot + Vec3(0f, 0f, r))
    }
    if (linePts.isNotEmpty()) {
      drawLines(toFloatBuffer(linePts.toFloatArray()), linePts.size / 8, identity, 0.64f, 0.90f, 0.21f, 0.95f)
    }
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
  }

  private fun drawParticlesOverlay(
    model: ModelAsset,
    project: SkinProject,
    boneTransforms: Map<String, Mat4>,
    tSec: Float,
    identity: FloatArray,
  ) {
    val projBoneById = project.model.bones.associateBy { it.id }
    val modelBoneByName = model.bones.associateBy { it.name }
    val mvp = FloatArray(16)
    Matrix.multiplyMM(mvp, 0, vpMatrix, 0, identity, 0)
    GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
    GLES20.glUniformMatrix4fv(modelLoc, 1, false, identity, 0)
    GLES20.glUniform1f(useTexLoc, 0f)
    GLES20.glUniform1f(lightEnabledLoc, 0f)

    for (pa in project.particleAttachments) {
      if (!pa.enabled) continue
      val projBone = projBoneById[pa.boneId]
      val targetBone = model.bones.firstOrNull { it.id == pa.boneId }
        ?: projBone?.let { modelBoneByName[it.name] }
        ?: model.bones.firstOrNull()
      val anchorLocal = (targetBone?.pivot ?: Vec3(0f, 1.0f, 0f)) + pa.offset
      val bMat = targetBone?.let { boneTransforms[it.id] } ?: Mat4.identity()
      val emitterPos = bMat.transformPoint(anchorLocal)

      val r = ((pa.colorArgb ushr 16) and 0xFF) / 255f
      val g = ((pa.colorArgb ushr 8) and 0xFF) / 255f
      val b = (pa.colorArgb and 0xFF) / 255f
      val count = pa.ratePerSec.toInt().coerceIn(4, 24)
      val baseSize = pa.particleSize.coerceIn(0.025f, 0.22f)

      for (i in 0 until count) {
        val phase = ((tSec * pa.speed.coerceAtLeast(0.15f) + i.toFloat() / count.toFloat()) % 1f + 1f) % 1f
        val angle = (i * 2.39996f) + phase * 3.2f
        val radius = 0.04f + phase * 0.28f
        val px = emitterPos.x + cos(angle) * radius
        val py = emitterPos.y + phase * (0.35f + pa.speed * 0.35f)
        val pz = emitterPos.z + sin(angle) * radius
        val sz = baseSize * (1f - phase * 0.65f)
        val alpha = (1f - phase).coerceIn(0.1f, 0.95f)

        val triData = floatArrayOf(
          // 2 intersecting glowing diamond quads (4 triangles)
          px, py + sz, pz, 0f, 1f, 0f, 0f, 0f,
          px - sz, py, pz, 0f, 1f, 0f, 0f, 0f,
          px + sz, py, pz, 0f, 1f, 0f, 0f, 0f,

          px, py - sz, pz, 0f, 1f, 0f, 0f, 0f,
          px + sz, py, pz, 0f, 1f, 0f, 0f, 0f,
          px - sz, py, pz, 0f, 1f, 0f, 0f, 0f,

          px, py + sz, pz, 0f, 1f, 0f, 0f, 0f,
          px, py, pz - sz, 0f, 1f, 0f, 0f, 0f,
          px, py, pz + sz, 0f, 1f, 0f, 0f, 0f,

          px, py - sz, pz, 0f, 1f, 0f, 0f, 0f,
          px, py, pz + sz, 0f, 1f, 0f, 0f, 0f,
          px, py, pz - sz, 0f, 1f, 0f, 0f, 0f,
        )
        GLES20.glUniform4f(colorLoc, r, g, b, alpha)
        bindVertexBuffer(toFloatBuffer(triData), 8)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 12)
      }
    }
  }

  private fun drawCutPlaneQuad(plane: CutPlane, identity: FloatArray) {
    val n = plane.normal.normalized()
    val up = if (abs(n.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
    val u = n.cross(up).normalized() * 0.9f
    val v = n.cross(u).normalized() * 0.9f
    val p0 = plane.origin - u - v
    val p1 = plane.origin + u - v
    val p2 = plane.origin + u + v
    val p3 = plane.origin - u + v

    val quadData = mutableListOf<Float>()
    for (pt in arrayOf(p0, p1, p2, p0, p2, p3)) {
      quadData += pt.x; quadData += pt.y; quadData += pt.z
      quadData += n.x; quadData += n.y; quadData += n.z
      quadData += 0f; quadData += 0f
    }
    val mvp = FloatArray(16)
    Matrix.multiplyMM(mvp, 0, vpMatrix, 0, identity, 0)
    GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
    GLES20.glUniformMatrix4fv(modelLoc, 1, false, identity, 0)
    GLES20.glUniform1f(useTexLoc, 0f)
    GLES20.glUniform1f(lightEnabledLoc, 0f)
    GLES20.glUniform4f(colorLoc, 0.88f, 0.34f, 0.99f, 0.32f)
    bindVertexBuffer(toFloatBuffer(quadData.toFloatArray()), 8)
    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
  }

  private fun drawWireBox(min: Vec3, max: Vec3, modelMat: FloatArray, r: Float, g: Float, b: Float, a: Float) {
    val pts = mutableListOf<Float>()
    val p000 = Vec3(min.x, min.y, min.z)
    val p100 = Vec3(max.x, min.y, min.z)
    val p110 = Vec3(max.x, max.y, min.z)
    val p010 = Vec3(min.x, max.y, min.z)
    val p001 = Vec3(min.x, min.y, max.z)
    val p101 = Vec3(max.x, min.y, max.z)
    val p111 = Vec3(max.x, max.y, max.z)
    val p011 = Vec3(min.x, max.y, max.z)
    val edges = arrayOf(
      p000 to p100, p100 to p110, p110 to p010, p010 to p000,
      p001 to p101, p101 to p111, p111 to p011, p011 to p001,
      p000 to p001, p100 to p101, p110 to p111, p010 to p011,
    )
    for ((s, e) in edges) appendLineFloats(pts, s, e)
    drawLines(toFloatBuffer(pts.toFloatArray()), pts.size / 8, modelMat, r, g, b, a)
  }

  private fun drawAxes(identity: FloatArray) {
    val buf = axesBuffer ?: return
    val mvp = FloatArray(16)
    Matrix.multiplyMM(mvp, 0, vpMatrix, 0, identity, 0)
    GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
    GLES20.glUniformMatrix4fv(modelLoc, 1, false, identity, 0)
    GLES20.glUniform1f(useTexLoc, 0f)
    GLES20.glUniform1f(lightEnabledLoc, 0f)
    bindVertexBuffer(buf, 8)
    GLES20.glUniform4f(colorLoc, 0.98f, 0.44f, 0.52f, 0.95f) // X
    GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
    GLES20.glUniform4f(colorLoc, 0.64f, 0.90f, 0.21f, 0.95f) // Y
    GLES20.glDrawArrays(GLES20.GL_LINES, 2, 2)
    GLES20.glUniform4f(colorLoc, 0.22f, 0.74f, 0.97f, 0.95f) // Z
    GLES20.glDrawArrays(GLES20.GL_LINES, 4, 2)
  }

  private fun drawLines(buf: FloatBuffer?, count: Int, modelMat: FloatArray, r: Float, g: Float, b: Float, a: Float) {
    if (buf == null || count <= 0) return
    val mvp = FloatArray(16)
    Matrix.multiplyMM(mvp, 0, vpMatrix, 0, modelMat, 0)
    GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
    GLES20.glUniformMatrix4fv(modelLoc, 1, false, modelMat, 0)
    GLES20.glUniform1f(uvModeLoc, 0f)
    GLES20.glUniform1f(useTexLoc, 0f)
    GLES20.glUniform1f(lightEnabledLoc, 0f)
    GLES20.glUniform4f(colorLoc, r, g, b, a)
    bindVertexBuffer(buf, 8)
    GLES20.glDrawArrays(GLES20.GL_LINES, 0, count)
  }

  private fun bindVertexBuffer(buf: FloatBuffer, floatsPerVert: Int) {
    val strideBytes = floatsPerVert * 4
    buf.position(0)
    GLES20.glEnableVertexAttribArray(posLoc)
    GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, strideBytes, buf)

    buf.position(3)
    GLES20.glEnableVertexAttribArray(normLoc)
    GLES20.glVertexAttribPointer(normLoc, 3, GLES20.GL_FLOAT, false, strideBytes, buf)

    buf.position(6)
    GLES20.glEnableVertexAttribArray(uvLoc)
    GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, strideBytes, buf)
  }

  /** Raycasts from normalized screen coordinates [-1, 1] into scene triangles. */
  fun pickAtNormalizedScreen(
    nx: Float,
    ny: Float,
    mode: SelectionToolMode,
    onPartSelected: (String) -> Unit,
    onTrianglesPicked: (partId: String, triangleIndices: Set<Int>) -> Unit,
  ) {
    val model = sceneModel ?: return
    val nearClip = floatArrayOf(nx, ny, -1f, 1f)
    val farClip = floatArrayOf(nx, ny, 1f, 1f)
    val nearWorld = FloatArray(4)
    val farWorld = FloatArray(4)
    Matrix.multiplyMV(nearWorld, 0, invVpMatrix, 0, nearClip, 0)
    Matrix.multiplyMV(farWorld, 0, invVpMatrix, 0, farClip, 0)
    if (abs(nearWorld[3]) < 1e-6f || abs(farWorld[3]) < 1e-6f) return

    val rayOrigin = Vec3(nearWorld[0] / nearWorld[3], nearWorld[1] / nearWorld[3], nearWorld[2] / nearWorld[3])
    val rayEnd = Vec3(farWorld[0] / farWorld[3], farWorld[1] / farWorld[3], farWorld[2] / farWorld[3])
    val rayDir = (rayEnd - rayOrigin).normalized()

    var bestT = Float.POSITIVE_INFINITY
    var bestPartId: String? = null
    var bestTriIdx = -1

    for (part in model.parts) {
      if (!part.visible) continue
      for (tIdx in part.triangles.indices) {
        val tri = part.triangles[tIdx]
        val v0 = part.vertices[tri.i0].position
        val v1 = part.vertices[tri.i1].position
        val v2 = part.vertices[tri.i2].position
        val hitT = rayTriangleIntersect(rayOrigin, rayDir, v0, v1, v2)
        if (hitT != null && hitT < bestT) {
          bestT = hitT
          bestPartId = part.id
          bestTriIdx = tIdx
        }
      }
    }

    val hitPartId = bestPartId ?: return
    if (mode == SelectionToolMode.ORBIT_PICK_PART) {
      onPartSelected(hitPartId)
    } else if (bestTriIdx >= 0) {
      onTrianglesPicked(hitPartId, setOf(bestTriIdx))
    }
  }

  private fun rayTriangleIntersect(orig: Vec3, dir: Vec3, v0: Vec3, v1: Vec3, v2: Vec3): Float? {
    val eps = 1e-6f
    val e1 = v1 - v0
    val e2 = v2 - v0
    val h = dir.cross(e2)
    val a = e1.dot(h)
    if (a > -eps && a < eps) return null
    val f = 1f / a
    val s = orig - v0
    val u = f * s.dot(h)
    if (u < 0f || u > 1f) return null
    val q = s.cross(e1)
    val v = f * dir.dot(q)
    if (v < 0f || u + v > 1f) return null
    val t = f * e2.dot(q)
    return if (t > eps) t else null
  }

  private fun uploadTextures(model: ModelAsset) {
    if (glTextureIds.isNotEmpty()) {
      val ids = glTextureIds.values.toIntArray()
      GLES20.glDeleteTextures(ids.size, ids, 0)
      glTextureIds.clear()
    }
    for (tex in model.textures) {
      val texHandle = IntArray(1)
      GLES20.glGenTextures(1, texHandle, 0)
      val id = texHandle[0]
      if (id == 0) continue
      GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
      GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
      GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
      GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
      GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
      val bmp = Bitmap.createBitmap(tex.argbPixels, tex.width, tex.height, Bitmap.Config.ARGB_8888)
      GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
      bmp.recycle()
      glTextureIds[tex.id] = id
    }
  }

  private fun buildGridAndAxes() {
    val gridPts = mutableListOf<Float>()
    val half = 4
    for (i in -half..half) {
      val f = i * 0.5f
      appendLineFloats(gridPts, Vec3(f, 0f, -half * 0.5f), Vec3(f, 0f, half * 0.5f))
      appendLineFloats(gridPts, Vec3(-half * 0.5f, 0f, f), Vec3(half * 0.5f, 0f, f))
    }
    gridVertexCount = gridPts.size / 8
    gridBuffer = toFloatBuffer(gridPts.toFloatArray())

    val axesPts = mutableListOf<Float>()
    appendLineFloats(axesPts, Vec3.ZERO, Vec3(1.1f, 0f, 0f))
    appendLineFloats(axesPts, Vec3.ZERO, Vec3(0f, 1.1f, 0f))
    appendLineFloats(axesPts, Vec3.ZERO, Vec3(0f, 0f, 1.1f))
    axesBuffer = toFloatBuffer(axesPts.toFloatArray())
  }

  private fun appendLineFloats(out: MutableList<Float>, a: Vec3, b: Vec3) {
    out += a.x; out += a.y; out += a.z; out += 0f; out += 1f; out += 0f; out += 0f; out += 0f
    out += b.x; out += b.y; out += b.z; out += 0f; out += 1f; out += 0f; out += 0f; out += 0f
  }

  private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
    ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
      put(arr)
      position(0)
    }

  private fun linkProgram(vs: String, fs: String): Int {
    val v = compileShader(GLES20.GL_VERTEX_SHADER, vs)
    val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
    val prog = GLES20.glCreateProgram()
    GLES20.glAttachShader(prog, v)
    GLES20.glAttachShader(prog, f)
    GLES20.glLinkProgram(prog)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val s = GLES20.glCreateShader(type)
    GLES20.glShaderSource(s, src)
    GLES20.glCompileShader(s)
    return s
  }
}
