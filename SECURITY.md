# Security Policy

## Scope & Privacy Design

**MineSkin 4D** processes all 3D models, textures, project saves, and `.mcpack` / `.zip` exports **100% locally on the user's device**:

- **Zero network telemetry or analytics** in the Android or Desktop builds.
- **Zero broad storage permissions** (`MANAGE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE`, and `READ_MEDIA_IMAGES` are not requested); imports and exports run exclusively through Android Storage Access Framework (`OpenDocument` / `CreateDocument`) and `FileProvider`.
- **No credential prompts** for Microsoft, Mojang, or Roblox accounts.
- **Zip-slip / path traversal checks** are enforced inside `PackageValidator` and `BedrockPackExporter.writeZipBytes`.

## Supported Versions

Only the latest release on the default branch receives security fixes.

## Reporting a Vulnerability

Please **do not** disclose exploitable parser bugs (e.g., malformed GLB/PNG buffer overflows or path traversal vectors) in public issues prior to triage.

1. Open a private GitHub Security Advisory on the repository if enabled, or contact maintainers with:
   - Affected module (`:core`, `:app`, `:desktop`, or `website/`)
   - Minimal reproduction file or steps
   - Expected vs actual behavior
2. Maintainers aim to acknowledge reports within 72 hours and ship a tested fix with unit regression coverage in `:core:test`.
