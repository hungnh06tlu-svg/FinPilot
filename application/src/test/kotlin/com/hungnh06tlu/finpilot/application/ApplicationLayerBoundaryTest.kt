package com.hungnh06tlu.finpilot.application

import org.junit.Assert.assertEquals
import org.junit.Test

class ApplicationLayerBoundaryTest {
  @Test
  fun applicationMarkerLinksToDomainLayer() {
    assertEquals("application", ApplicationLayerMarker.LAYER_NAME)
    assertEquals("domain", ApplicationLayerMarker.domainLayer)
  }
}
