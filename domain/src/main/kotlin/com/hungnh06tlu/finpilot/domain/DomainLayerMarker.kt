package com.hungnh06tlu.finpilot.domain

/**
 * Pure Kotlin Domain Core layer boundary marker (ADR-017).
 * Financial models, Money arithmetic, and invariants are deferred to P01-002+ and P02.
 */
object DomainLayerMarker {
  const val LAYER_NAME: String = "domain"
}
