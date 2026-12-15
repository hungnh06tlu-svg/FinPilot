package com.hungnh06tlu.finpilot.application

import com.hungnh06tlu.finpilot.domain.DomainLayerMarker

/**
 * Application API / UI Contract boundary marker (ADR-014).
 * Presentation communicates exclusively through this layer.
 * DTOs, ports, and Use Case contracts are deferred to P01-002+.
 */
interface ApplicationContract

object ApplicationLayerMarker {
  const val LAYER_NAME: String = "application"
  val domainLayer: String = DomainLayerMarker.LAYER_NAME
}
