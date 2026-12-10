package com.mineskin4d.core.scene

import com.mineskin4d.core.model.BoundingBox
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.Vec3
import kotlin.math.abs

object SceneNormalizer {
  const val MINECRAFT_PLAYER_HEIGHT_METERS = 1.80f

  /**
   * Centers the model on X/Z, rests its lowest vertex on Y=0, and scales its height
   * to ~1.80m (standard Minecraft humanoid height = 28.8-32 Bedrock px).
   */
  fun normalizeToPlayerScale(
    model: ModelAsset,
    targetHeightMeters: Float = MINECRAFT_PLAYER_HEIGHT_METERS,
  ): ModelAsset {
    val bounds = model.bounds
    if (!bounds.isValid) return model
    val height = bounds.size.y
    val scale = if (height > 1e-4f) targetHeightMeters / height else 1f
    val centerX = bounds.center.x
    val minY = bounds.min.y
    val centerZ = bounds.center.z

    fun transformPoint(p: Vec3): Vec3 =
      Vec3(
        (p.x - centerX) * scale,
        (p.y - minY) * scale,
        (p.z - centerZ) * scale,
      )

    val newParts = model.parts.map { part ->
      part.copy(
        vertices = part.vertices.map { v ->
          v.copy(position = transformPoint(v.position))
        }
      )
    }
    val newBones = model.bones.map { b ->
      b.copy(pivot = transformPoint(b.pivot))
    }
    return model.copy(parts = newParts, bones = newBones)
  }

  /** Converts a Z-up scene (e.g., certain Blender/CAD exports) to Y-up. */
  fun convertZUpToYUp(model: ModelAsset): ModelAsset {
    fun rot(v: Vec3) = Vec3(v.x, v.z, -v.y)
    val newParts = model.parts.map { part ->
      part.copy(
        vertices = part.vertices.map { v ->
          v.copy(position = rot(v.position), normal = rot(v.normal).normalized())
        }
      )
    }
    val newBones = model.bones.map { b -> b.copy(pivot = rot(b.pivot)) }
    return model.copy(parts = newParts, bones = newBones)
  }

  fun computeWorldBounds(model: ModelAsset): BoundingBox = model.bounds

  fun estimateSymmetryScoreX(model: ModelAsset): Float {
    val pts = model.parts.flatMap { it.vertices }.map { it.position }
    if (pts.isEmpty()) return 0f
    val sample = if (pts.size > 400) pts.chunked(pts.size / 400).map { it.first() } else pts
    var matched = 0
    val tol = 0.08f
    for (p in sample) {
      val mirrored = Vec3(-p.x, p.y, p.z)
      if (sample.any { abs(it.x - mirrored.x) < tol && abs(it.y - mirrored.y) < tol && abs(it.z - mirrored.z) < tol }) {
        matched++
      }
    }
    return matched.toFloat() / sample.size.toFloat()
  }
}

class UndoRedoHistory<T>(private val maxEntries: Int = 32) {
  private val undoStack = ArrayDeque<T>()
  private val redoStack = ArrayDeque<T>()

  val canUndo: Boolean get() = undoStack.isNotEmpty()
  val canRedo: Boolean get() = redoStack.isNotEmpty()
  val undoCount: Int get() = undoStack.size
  val redoCount: Int get() = redoStack.size

  fun pushCheckpoint(snapshot: T) {
    undoStack.addLast(snapshot)
    while (undoStack.size > maxEntries) undoStack.removeFirst()
    redoStack.clear()
  }

  fun undo(current: T): T? {
    if (undoStack.isEmpty()) return null
    val prev = undoStack.removeLast()
    redoStack.addLast(current)
    return prev
  }

  fun redo(current: T): T? {
    if (redoStack.isEmpty()) return null
    val next = redoStack.removeLast()
    undoStack.addLast(current)
    return next
  }

  fun clear() {
    undoStack.clear()
    redoStack.clear()
  }
}
