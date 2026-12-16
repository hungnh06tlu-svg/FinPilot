package com.hungnh06tlu.finpilot.application.contract

internal object ContractIdValidator {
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
 * Presentation-facing strongly typed Space identifier (`ADR-013`, `ADR-014`).
 */
@JvmInline
value class SpaceRef(val value: String) {
  init {
    ContractIdValidator.validate(value, "SpaceRef")
  }

  override fun toString(): String = value
}

/**
 * Presentation-facing strongly typed Account identifier.
 */
@JvmInline
value class AccountRef(val value: String) {
  init {
    ContractIdValidator.validate(value, "AccountRef")
  }

  override fun toString(): String = value
}

/**
 * Presentation-facing strongly typed Category identifier.
 */
@JvmInline
value class CategoryRef(val value: String) {
  init {
    ContractIdValidator.validate(value, "CategoryRef")
  }

  override fun toString(): String = value
}

/**
 * Presentation-facing strongly typed Transaction identifier.
 */
@JvmInline
value class TransactionRef(val value: String) {
  init {
    ContractIdValidator.validate(value, "TransactionRef")
  }

  override fun toString(): String = value
}

/**
 * Presentation-facing canonical uppercase currency identifier defaulting to `VND`.
 */
@JvmInline
value class ContractCurrency private constructor(val value: String) {
  init {
    require(value.length == 3 && value.all { it in 'A'..'Z' }) {
      "ContractCurrency must be a 3-letter canonical uppercase ASCII code, was: '$value'"
    }
  }

  override fun toString(): String = value

  companion object {
    val VND: ContractCurrency = ContractCurrency("VND")
    val DEFAULT: ContractCurrency = VND

    fun of(raw: String): ContractCurrency {
      val trimmed = raw.trim()
      require(trimmed.length == 3) {
        "ContractCurrency must be exactly 3 alphabetic characters, was: '$raw'"
      }
      val canonical = buildString(3) {
        for (ch in trimmed) {
          when (ch) {
            in 'A'..'Z' -> append(ch)
            in 'a'..'z' -> append((ch.code - ('a'.code - 'A'.code)).toChar())
            else -> throw IllegalArgumentException(
              "ContractCurrency must contain only ASCII letters A-Z, was: '$raw'"
            )
          }
        }
      }
      return ContractCurrency(canonical)
    }

    operator fun invoke(raw: String): ContractCurrency = of(raw)
  }
}

/**
 * Immutable active Space context passed across Application API boundaries
 * to enforce single-Space isolation (`FINANCIAL_RULES.md` §2).
 */
data class SpaceContext(
  val spaceRef: SpaceRef,
  val currency: ContractCurrency = ContractCurrency.VND,
)
