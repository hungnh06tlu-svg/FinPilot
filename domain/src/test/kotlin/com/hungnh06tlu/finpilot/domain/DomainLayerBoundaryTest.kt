package com.hungnh06tlu.finpilot.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DomainLayerBoundaryTest {
  @Test
  fun domainMarkerIdentifiesPureDomainLayer() {
    assertEquals("domain", DomainLayerMarker.LAYER_NAME)
  }
}
