package com.mineskin4d.core.segmentation

import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.BoundingBox
import com.mineskin4d.core.model.MeshPart
import com.mineskin4d.core.model.Triangle
import com.mineskin4d.core.model.Vec2
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.model.Vertex
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

data class CutPlane(
  val origin: Vec3,
  val normal: Vec3,
)

data class CutPreviewResult(
  val frontPart: MeshPart?,
  val backPart: MeshPart?,
  val cutEdgeCount: Int,
  val capTrianglesAdded: Int,
)

data class PartSuggestion(
  val suggestedBone: BedrockBoneType,
  val confidenceLabel: String,
  val rationale: String,
)

object MeshSegmenter {
  private val PART_PALETTE = intArrayOf(
    0xFF9D6CFF.toInt(),
    0xFF38BDF8.toInt(),
    0xFFA3E635.toInt(),
    0xFFE056FD.toInt(),
    0xFFFBBF24.toInt(),
    0xFF34D399.toInt(),
  )

  /**
   * Detects disconnected mesh islands using spatially welded vertices so UV-split boxes
   * stay intact as single islands. Never mislabels small islands as hands automatically.
   */
  fun splitConnectedComponents(part: MeshPart): List<MeshPart> {
    if (part.triangles.isEmpty()) return listOf(part)

    val adj = buildTriangleAdjacency(part)
    val visited = BooleanArray(part.triangles.size)
    val components = mutableListOf<List<Int>>()

    for (tIdx in part.triangles.indices) {
      if (visited[tIdx]) continue
      val comp = mutableListOf<Int>()
      val queue = ArrayDeque<Int>()
      queue.addLast(tIdx)
      visited[tIdx] = true
      while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        comp += cur
        for (nb in adj[cur]) {
          if (!visited[nb]) {
            visited[nb] = true
            queue.addLast(nb)
          }
        }
      }
      components += comp
    }

    if (components.size <= 1) return listOf(part)

    return components.mapIndexed { idx, triIndices ->
      extractSubMesh(
        source = part,
        triangleIndices = triIndices.toSet(),
        newName = "${part.name}_island_${idx + 1}",
        tintArgb = PART_PALETTE[idx % PART_PALETTE.size],
      )
    }
  }

  /** Flood-fills connected triangles starting from [seedTriangleIndex]. */
  fun selectConnectedRegion(part: MeshPart, seedTriangleIndex: Int): Set<Int> {
    if (seedTriangleIndex !in part.triangles.indices) return emptySet()
    val adj = buildTriangleAdjacency(part)
    val visited = linkedSetOf<Int>()
    val queue = ArrayDeque<Int>()
    queue.addLast(seedTriangleIndex)
    visited += seedTriangleIndex
    while (queue.isNotEmpty()) {
      val cur = queue.removeFirst()
      for (nb in adj[cur]) {
        if (visited.add(nb)) queue.addLast(nb)
      }
    }
    return visited
  }

  /** Separates a MeshPart by triangle materialIndex when multiple materials share one mesh. */
  fun splitByMaterial(part: MeshPart): List<MeshPart> {
    val groups = part.triangles.indices.groupBy { part.triangles[it].materialIndex }
    if (groups.size <= 1) return listOf(part)
    return groups.entries.mapIndexed { idx, (matIdx, triIndices) ->
      extractSubMesh(
        source = part,
        triangleIndices = triIndices.toSet(),
        newName = "${part.name}_mat_$matIdx",
        tintArgb = PART_PALETTE[idx % PART_PALETTE.size],
      )
    }
  }

  /** Splits [part] into two parts: [selectedTriangles] and the remaining triangles. */
  fun splitByTriangles(
    part: MeshPart,
    selectedTriangles: Set<Int>,
    selectedName: String,
    remainderName: String = "${part.name}_remainder",
  ): Pair<MeshPart?, MeshPart?> {
    val validSel = selectedTriangles.filter { it in part.triangles.indices }.toSet()
    if (validSel.isEmpty()) return null to part
    val remaining = part.triangles.indices.filter { it !in validSel }.toSet()
    val selPart = extractSubMesh(part, validSel, selectedName, PART_PALETTE[1])
    val remPart = if (remaining.isNotEmpty()) extractSubMesh(part, remaining, remainderName, part.previewTintArgb) else null
    return selPart to remPart
  }

  /** Merges multiple MeshParts back into one combined MeshPart. */
  fun mergeParts(parts: List<MeshPart>, mergedName: String): MeshPart {
    require(parts.isNotEmpty()) { "Cannot merge empty part list" }
    val verts = mutableListOf<Vertex>()
    val tris = mutableListOf<Triangle>()
    for (p in parts) {
      val offset = verts.size
      verts.addAll(p.vertices)
      for (t in p.triangles) {
        tris += Triangle(t.i0 + offset, t.i1 + offset, t.i2 + offset, t.materialIndex)
      }
    }
    return MeshPart(
      id = "part_${UUID.randomUUID().toString().take(8)}",
      name = mergedName,
      vertices = verts,
      triangles = tris,
      materialId = parts.first().materialId,
      assignedBoneId = parts.first().assignedBoneId,
      previewTintArgb = parts.first().previewTintArgb,
    )
  }

  /** Finds mirror counterpart triangles across the X = 0 symmetry plane. */
  fun findSymmetricTriangles(
    part: MeshPart,
    selectedTriangles: Set<Int>,
    tolerance: Float = 0.06f,
  ): Set<Int> {
    if (selectedTriangles.isEmpty()) return emptySet()
    val centroids = part.triangles.map { tri ->
      (part.vertices[tri.i0].position + part.vertices[tri.i1].position + part.vertices[tri.i2].position) / 3f
    }
    val out = linkedSetOf<Int>()
    for (idx in selectedTriangles) {
      val c = centroids.getOrNull(idx) ?: continue
      val mirror = Vec3(-c.x, c.y, c.z)
      var bestIdx = -1
      var bestDist = tolerance * tolerance
      for (j in centroids.indices) {
        if (j in selectedTriangles) continue
        val d2 = (centroids[j] - mirror).lengthSquared()
        if (d2 <= bestDist) {
          bestDist = d2
          bestIdx = j
        }
      }
      if (bestIdx >= 0) out += bestIdx
    }
    return out
  }

  /**
   * Slices [part] cleanly along [plane], splitting straddling triangles with interpolated UVs/normals
   * and optionally adding planar cap triangles over cut loops.
   */
  fun sliceByCutPlane(
    part: MeshPart,
    plane: CutPlane,
    generateCap: Boolean = true,
  ): CutPreviewResult {
    val n = plane.normal.normalized()
    val frontVerts = mutableListOf<Vertex>()
    val frontTris = mutableListOf<Triangle>()
    val backVerts = mutableListOf<Vertex>()
    val backTris = mutableListOf<Triangle>()
    val cutSegments = mutableListOf<Pair<Vec3, Vec3>>()

    fun signedDist(p: Vec3): Float = (p - plane.origin).dot(n)

    fun interpVertex(a: Vertex, b: Vertex, t: Float): Vertex {
      val pos = a.position + (b.position - a.position) * t
      val norm = (a.normal + (b.normal - a.normal) * t).normalized()
      val uv = Vec2(a.uv.u + (b.uv.u - a.uv.u) * t, a.uv.v + (b.uv.v - a.uv.v) * t)
      return Vertex(pos, norm, uv, a.skinWeights)
    }

    fun emitTri(verts: MutableList<Vertex>, tris: MutableList<Triangle>, v0: Vertex, v1: Vertex, v2: Vertex, matIdx: Int) {
      val b = verts.size
      verts += v0
      verts += v1
      verts += v2
      tris += Triangle(b, b + 1, b + 2, matIdx)
    }

    for (tri in part.triangles) {
      val v = arrayOf(part.vertices[tri.i0], part.vertices[tri.i1], part.vertices[tri.i2])
      val d = floatArrayOf(signedDist(v[0].position), signedDist(v[1].position), signedDist(v[2].position))
      val front = mutableListOf<Vertex>()
      val back = mutableListOf<Vertex>()
      val crossPoints = mutableListOf<Vec3>()

      for (i in 0 until 3) {
        val j = (i + 1) % 3
        val vi = v[i]
        val vj = v[j]
        val di = d[i]
        val dj = d[j]

        if (di >= -1e-5f) front += vi
        if (di <= 1e-5f) back += vi

        if ((di > 1e-5f && dj < -1e-5f) || (di < -1e-5f && dj > 1e-5f)) {
          val t = (di / (di - dj)).coerceIn(0f, 1f)
          val mid = interpVertex(vi, vj, t)
          front += mid
          back += mid
          crossPoints += mid.position
        }
      }

      if (crossPoints.size >= 2) {
        cutSegments += crossPoints[0] to crossPoints[1]
      }

      if (front.size >= 3) {
        for (k in 1 until front.size - 1) {
          emitTri(frontVerts, frontTris, front[0], front[k], front[k + 1], tri.materialIndex)
        }
      }
      if (back.size >= 3) {
        for (k in 1 until back.size - 1) {
          emitTri(backVerts, backTris, back[0], back[k], back[k + 1], tri.materialIndex)
        }
      }
    }

    var capAdded = 0
    if (generateCap && cutSegments.size >= 3) {
      // Fan-cap cut boundary around cut centroid (best-effort planar cap for convex/simple cross sections)
      val centroid = cutSegments.fold(Vec3.ZERO) { acc, s -> acc + s.first + s.second } / (cutSegments.size * 2f)
      for ((a, b) in cutSegments) {
        if ((a - b).lengthSquared() > 1e-8f) {
          // Back side cap faces +n; Front side cap faces -n
          emitTri(backVerts, backTris, Vertex(centroid, n, Vec2(0.5f, 0.5f)), Vertex(a, n, Vec2(0.5f, 0.5f)), Vertex(b, n, Vec2(0.5f, 0.5f)), 0)
          emitTri(frontVerts, frontTris, Vertex(centroid, n * -1f, Vec2(0.5f, 0.5f)), Vertex(b, n * -1f, Vec2(0.5f, 0.5f)), Vertex(a, n * -1f, Vec2(0.5f, 0.5f)), 0)
          capAdded += 2
        }
      }
    }

    val frontPart = if (frontTris.isNotEmpty()) {
      MeshPart(
        id = "part_${UUID.randomUUID().toString().take(8)}",
        name = "${part.name}_top",
        vertices = frontVerts,
        triangles = frontTris,
        materialId = part.materialId,
        assignedBoneId = part.assignedBoneId,
        previewTintArgb = PART_PALETTE[1],
      )
    } else null

    val backPart = if (backTris.isNotEmpty()) {
      MeshPart(
        id = "part_${UUID.randomUUID().toString().take(8)}",
        name = "${part.name}_base",
        vertices = backVerts,
        triangles = backTris,
        materialId = part.materialId,
        assignedBoneId = part.assignedBoneId,
        previewTintArgb = part.previewTintArgb,
      )
    } else null

    return CutPreviewResult(
      frontPart = frontPart,
      backPart = backPart,
      cutEdgeCount = cutSegments.size,
      capTrianglesAdded = capAdded,
    )
  }

  /**
   * Spatial/bounds heuristic suggesting an anatomical Bedrock target bone.
   * Explicitly returns a suggestion with rationale; never guaranteed AI recognition.
   */
  fun suggestPartAssignment(part: MeshPart, modelBounds: BoundingBox): PartSuggestion {
    val pb = part.bounds
    val totalH = modelBounds.size.y.coerceAtLeast(0.01f)
    val totalW = modelBounds.size.x.coerceAtLeast(0.01f)
    val relCenterY = (pb.center.y - modelBounds.min.y) / totalH
    val relCenterX = (pb.center.x - modelBounds.center.x) / (totalW * 0.5f)
    val relCenterZ = (pb.center.z - modelBounds.center.z) / modelBounds.size.z.coerceAtLeast(0.01f)
    val nameLower = part.name.lowercase()

    // Check explicit part & accessory name hints first, then spatial & silhouette heuristics
    return when {
      "wing" in nameLower || "feather" in nameLower || "jetpack" in nameLower ->
        if (relCenterX >= 0f || "left" in nameLower || "_l" in nameLower) {
          PartSuggestion(BedrockBoneType.WING_LEFT, "Accessory Heuristic (Wing)", "Left wing/jetpack part anchored to upper back.")
        } else {
          PartSuggestion(BedrockBoneType.WING_RIGHT, "Accessory Heuristic (Wing)", "Right wing/jetpack part anchored to upper back.")
        }
      "wheel" in nameLower || "tire" in nameLower || "tyre" in nameLower || "rim" in nameLower || "rotor" in nameLower ->
        PartSuggestion(BedrockBoneType.WHEEL, "Mechanical Heuristic (Wheel)", "Wheel/rotor detected for 360° axle rotation.")
      "spike" in nameLower || "horn" in nameLower || "thorn" in nameLower || "fin" in nameLower || "claw" in nameLower ->
        PartSuggestion(BedrockBoneType.SPIKE, "Accessory Heuristic (Spike)", "Spike/horn part detected; can pulse or attach to armor.")
      "sword" in nameLower || "blade" in nameLower || "katana" in nameLower || "weapon" in nameLower || "axe" in nameLower || "staff" in nameLower || "gun" in nameLower || "handle" in nameLower ->
        PartSuggestion(BedrockBoneType.SWORD, "Equipment Heuristic (Weapon)", "Weapon/sword part parented cleanly to rightArm.")
      "shield" in nameLower || "buckler" in nameLower ->
        PartSuggestion(BedrockBoneType.SHIELD, "Equipment Heuristic (Shield)", "Offhand shield parented cleanly to leftArm.")
      "tail" in nameLower ->
        PartSuggestion(BedrockBoneType.TAIL, "Accessory Heuristic (Tail)", "Tail part anchored to lower torso/body.")
      "cape" in nameLower || "cloak" in nameLower || "scarf" in nameLower ->
        PartSuggestion(BedrockBoneType.CAPE, "Accessory Heuristic (Cape)", "Cape/cloak part anchored to upper back.")
      "head" in nameLower || "visor" in nameLower || "helmet" in nameLower || "hair" in nameLower || "face" in nameLower || "hat" in nameLower ->
        PartSuggestion(BedrockBoneType.HEAD, "Heuristic (Name + Upper Bounds)", "Part name and upper position match Head.")
      "rightarm" in nameLower || "right_arm" in nameLower || "rarm" in nameLower || ("right" in nameLower && "arm" in nameLower) || ("right" in nameLower && "hand" in nameLower) ->
        PartSuggestion(BedrockBoneType.RIGHT_ARM, "Name Heuristic", "Part name matches Right Arm.")
      "leftarm" in nameLower || "left_arm" in nameLower || "larm" in nameLower || ("left" in nameLower && "arm" in nameLower) || ("left" in nameLower && "hand" in nameLower) ->
        PartSuggestion(BedrockBoneType.LEFT_ARM, "Name Heuristic", "Part name matches Left Arm.")
      "rightleg" in nameLower || "right_leg" in nameLower || "rleg" in nameLower || ("right" in nameLower && ("leg" in nameLower || "foot" in nameLower || "boot" in nameLower)) ->
        PartSuggestion(BedrockBoneType.RIGHT_LEG, "Name Heuristic", "Part name matches Right Leg.")
      "leftleg" in nameLower || "left_leg" in nameLower || "lleg" in nameLower || ("left" in nameLower && ("leg" in nameLower || "foot" in nameLower || "boot" in nameLower)) ->
        PartSuggestion(BedrockBoneType.LEFT_LEG, "Name Heuristic", "Part name matches Left Leg.")
      "torso" in nameLower || "chest" in nameLower || "upperbody" in nameLower || "lowerbody" in nameLower ->
        PartSuggestion(BedrockBoneType.BODY, "Name Heuristic", "Part name matches Torso/Body.")
      relCenterY > 0.76f && abs(relCenterX) < 0.35f ->
        PartSuggestion(BedrockBoneType.HEAD, "Spatial Suggestion", "Located in top 24% centered region.")
      relCenterY < 0.44f && relCenterX < -0.05f ->
        PartSuggestion(BedrockBoneType.RIGHT_LEG, "Spatial Suggestion", "Located in lower-right (-X) quadrant.")
      relCenterY < 0.44f && relCenterX > 0.05f ->
        PartSuggestion(BedrockBoneType.LEFT_LEG, "Spatial Suggestion", "Located in lower-left (+X) quadrant.")
      relCenterY in 0.38f..0.82f && relCenterX < -0.45f ->
        PartSuggestion(BedrockBoneType.RIGHT_ARM, "Spatial Suggestion", "Located on outer -X side at torso height.")
      relCenterY in 0.38f..0.82f && relCenterX > 0.45f ->
        PartSuggestion(BedrockBoneType.LEFT_ARM, "Spatial Suggestion", "Located on outer +X side at torso height.")
      relCenterY in 0.45f..0.85f && relCenterZ < -0.35f && abs(relCenterX) > 0.25f ->
        if (relCenterX >= 0f) {
          PartSuggestion(BedrockBoneType.WING_LEFT, "Back-Wing Spatial Suggestion", "Rear upper offset suggests Left Wing/Back accessory.")
        } else {
          PartSuggestion(BedrockBoneType.WING_RIGHT, "Back-Wing Spatial Suggestion", "Rear upper offset suggests Right Wing/Back accessory.")
        }
      relCenterY in 0.42f..0.78f && abs(relCenterX) <= 0.45f ->
        PartSuggestion(BedrockBoneType.BODY, "Spatial Suggestion", "Centered at torso elevation.")
      else ->
        PartSuggestion(BedrockBoneType.ACCESSORY, "Spatial Suggestion", "Extra/accessory part; auto-child bone recommended.")
    }
  }

  private fun extractSubMesh(
    source: MeshPart,
    triangleIndices: Set<Int>,
    newName: String,
    tintArgb: Int,
  ): MeshPart {
    val remap = HashMap<Int, Int>()
    val newVerts = mutableListOf<Vertex>()
    val newTris = mutableListOf<Triangle>()

    for (tIdx in triangleIndices.sorted()) {
      val tri = source.triangles[tIdx]
      val ni0 = remap.getOrPut(tri.i0) { newVerts.add(source.vertices[tri.i0]); newVerts.lastIndex }
      val ni1 = remap.getOrPut(tri.i1) { newVerts.add(source.vertices[tri.i1]); newVerts.lastIndex }
      val ni2 = remap.getOrPut(tri.i2) { newVerts.add(source.vertices[tri.i2]); newVerts.lastIndex }
      newTris += Triangle(ni0, ni1, ni2, tri.materialIndex)
    }

    return MeshPart(
      id = "part_${UUID.randomUUID().toString().take(8)}",
      name = newName,
      vertices = newVerts,
      triangles = newTris,
      materialId = source.materialId,
      visible = source.visible,
      assignedBoneId = source.assignedBoneId,
      sourceNodeName = source.sourceNodeName,
      previewTintArgb = tintArgb,
    )
  }

  private fun buildTriangleAdjacency(part: MeshPart): Array<MutableList<Int>> {
    // Quantize vertex positions to weld coincident vertices across UV seams
    fun quantKey(v: Vec3): Triple<Long, Long, Long> =
      Triple((v.x * 1000f).roundToLong(), (v.y * 1000f).roundToLong(), (v.z * 1000f).roundToLong())

    val vertToTris = HashMap<Triple<Long, Long, Long>, MutableList<Int>>()
    part.triangles.forEachIndexed { tIdx, tri ->
      listOf(tri.i0, tri.i1, tri.i2).forEach { vi ->
        val key = quantKey(part.vertices[vi].position)
        vertToTris.getOrPut(key) { mutableListOf() }.add(tIdx)
      }
    }

    val adj = Array(part.triangles.size) { mutableListOf<Int>() }
    for (tris in vertToTris.values) {
      if (tris.size <= 1) continue
      for (i in tris.indices) {
        val a = tris[i]
        for (j in i + 1 until tris.size) {
          val b = tris[j]
          adj[a].add(b)
          adj[b].add(a)
        }
      }
    }
    return adj
  }
}
