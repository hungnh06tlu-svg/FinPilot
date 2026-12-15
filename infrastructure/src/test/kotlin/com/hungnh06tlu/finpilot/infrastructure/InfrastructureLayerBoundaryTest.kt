package com.hungnh06tlu.finpilot.infrastructure

import com.hungnh06tlu.finpilot.application.ApplicationContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InfrastructureLayerBoundaryTest {
  @Test
  fun infrastructureMarkerImplementsApplicationContract() {
    assertEquals("infrastructure", InfrastructureLayerMarker.LAYER_NAME)
    assertTrue(ApplicationContract::class.java.isAssignableFrom(InfrastructureLayerMarker::class.java))
  }
}
