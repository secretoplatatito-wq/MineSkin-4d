# Bedrock Geometry Conversion Pipeline

1. **Transform & Scale Normalization**: `SceneNormalizer` centers X/Z around `0`, aligns the lowest vertex to `Y = 0`, and scales character height to `1.80m` (28.8 Bedrock pixels at 16 px/m).
2. **Bone Grouping**: `RigEngine` groups visible `MeshPart`s by assigned `Bone`. Unassigned parts fall back to `body` with an explicit validation warning. Smooth skin weights from `.glb` rigs are reported and mapped to rigid Bedrock bone groups.
3. **Voxelization**: Triangles in each bone group are rasterized onto a 3D grid at the selected `ConversionProfile` density (`Standard 3D`: 6/m, `Enhanced 4D`: 10/m, `Advanced 8D`: 16/m, or `Custom`: 4..20/m), with configurable `surfaceDetailLevel` (`Off..High`) and optional `optimizeToBudget` auto-scaling.
4. **3D Greedy Cuboid Merging**: Contiguous occupied voxels sharing quantized color slots (`colorQuantizeStep`) are merged along X, Z, and Y into maximal axis-aligned cuboids (`BedrockConverter.greedyMergeVoxels`), minimizing mobile cube count without emitting deprecated `poly_mesh`.
5. **Atlas Packing**: Quantized colors and surface-projected source texels are packed into a power-of-two RGBA PNG (`64px`–`512px`) using pure-JVM `PngCodec`, with per-face UV rects assigned to every cuboid.
6. **Determinism**: Identical projects and profiles yield an identical SHA-256 `deterministicHash`.
