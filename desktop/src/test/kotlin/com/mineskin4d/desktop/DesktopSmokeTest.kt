package com.mineskin4d.desktop

import com.mineskin4d.core.exporter.BedrockPackExporter
import com.mineskin4d.core.geometry.BedrockConverter
import com.mineskin4d.core.importer.StarterTemplates
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.ProfilePreset
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.validation.PackageValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSmokeTest {
  @Test
  fun `shared core conversion and validation succeed from desktop module`() {
    val model = StarterTemplates.createIronSentinelRigged()
    val conv = BedrockConverter.convert(model, ConversionProfile.forPreset(ProfilePreset.STANDARD_3D))
    val project = SkinProject(
      id = "desktop-smoke",
      name = "Desktop Sentinel",
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
      model = model,
      convertedGeometry = conv.geometry,
      bakedAtlasTexture = conv.bakedTexture,
      conversionReport = conv.report,
    )
    val pkg = BedrockPackExporter.buildExportPackage(project, ExportRoute.STANDARD_SKIN_PACK)
    val issues = PackageValidator.validateProjectAndPackage(project, pkg)
    assertFalse(issues.any { it.severity == ValidationSeverity.ERROR })
    assertTrue(BedrockPackExporter.writeZipBytes(pkg.files).isNotEmpty())
  }
}
