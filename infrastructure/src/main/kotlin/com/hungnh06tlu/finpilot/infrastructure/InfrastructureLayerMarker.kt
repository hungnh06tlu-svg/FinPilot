package com.hungnh06tlu.finpilot.infrastructure

import com.hungnh06tlu.finpilot.application.ApplicationContract

/**
 * Infrastructure layer boundary marker (ADR-015, ADR-017).
 * GIS, Drive AppDataFolder, and optional non-authoritative cache adapters
 * are deferred to P01-004+.
 */
object InfrastructureLayerMarker : ApplicationContract {
  const val LAYER_NAME: String = "infrastructure"
}
