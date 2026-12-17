package com.hungnh06tlu.finpilot.infrastructure

import com.hungnh06tlu.finpilot.application.ApplicationContract
import com.hungnh06tlu.finpilot.application.port.ManifestRepository
import com.hungnh06tlu.finpilot.application.port.SpaceRepository
import com.hungnh06tlu.finpilot.infrastructure.auth.FinPilotOAuthConstants
import com.hungnh06tlu.finpilot.infrastructure.drive.AppDataJsonCodec
import com.hungnh06tlu.finpilot.infrastructure.drive.DriveAppDataConstants
import com.hungnh06tlu.finpilot.infrastructure.drive.DriveManifestRepository
import com.hungnh06tlu.finpilot.infrastructure.drive.DriveSpaceRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InfrastructureLayerBoundaryTest {
  @Test
  fun infrastructureMarkerImplementsApplicationContract() {
    assertEquals("infrastructure", InfrastructureLayerMarker.LAYER_NAME)
    assertTrue(ApplicationContract::class.java.isAssignableFrom(InfrastructureLayerMarker::class.java))
  }

  @Test
  fun driveRepositoriesImplementApplicationPortsAndEnforceAppDataScope() {
    assertTrue(ManifestRepository::class.java.isAssignableFrom(DriveManifestRepository::class.java))
    assertTrue(SpaceRepository::class.java.isAssignableFrom(DriveSpaceRepository::class.java))
    assertEquals("appDataFolder", DriveAppDataConstants.APP_DATA_FOLDER)
    assertEquals("manifest.json", AppDataJsonCodec.MANIFEST_FILE_NAME)
    assertEquals(
      "https://www.googleapis.com/auth/drive.appdata",
      FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE,
    )
  }
}
