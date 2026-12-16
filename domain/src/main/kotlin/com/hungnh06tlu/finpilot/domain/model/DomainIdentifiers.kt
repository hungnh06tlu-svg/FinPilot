package com.hungnh06tlu.finpilot.domain.model

internal object DomainIdValidator {
  private val validPattern = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")

  fun validate(raw: String, typeName: String): String {
    require(raw.isNotBlank()) { "$typeName must not be blank." }
    require(raw == raw.trim()) { "$typeName must not contain leading or trailing whitespace." }
    require(!raw.contains("..")) { "$typeName must not contain '..'." }
    require(validPattern.matches(raw)) {
      "$typeName contains invalid characters or exceeds 128 characters: '$raw'"
    }
    return raw
  }
}

/**
 * Strongly typed identifier for an isolated FinPilot Space (`ADR-001`, `ADR-017`).
 */
@JvmInline
value class SpaceId(val value: String) {
  init {
    DomainIdValidator.validate(value, "SpaceId")
  }

  override fun toString(): String = value
}

/**
 * Strongly typed identifier for an Account scoped to a single Space.
 */
@JvmInline
value class AccountId(val value: String) {
  init {
    DomainIdValidator.validate(value, "AccountId")
  }

  override fun toString(): String = value
}

/**
 * Strongly typed identifier for a Category scoped to a single Space.
 */
@JvmInline
value class CategoryId(val value: String) {
  init {
    DomainIdValidator.validate(value, "CategoryId")
  }

  override fun toString(): String = value
}

/**
 * Strongly typed identifier for a financial Transaction scoped to a single Space.
 */
@JvmInline
value class TransactionId(val value: String) {
  init {
    DomainIdValidator.validate(value, "TransactionId")
  }

  override fun toString(): String = value
}
