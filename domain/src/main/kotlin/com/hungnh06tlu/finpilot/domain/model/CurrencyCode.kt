package com.hungnh06tlu.finpilot.domain.model

/**
 * Immutable canonical uppercase ISO-style currency code (`ADR-002`).
 * Default FinPilot MVP currency is `VND` (one currency per Space, no floating-point representation).
 */
@JvmInline
value class CurrencyCode private constructor(val value: String) {
  init {
    require(isCanonicalUppercaseAsciiCode(value)) {
      "CurrencyCode must be a 3-letter canonical uppercase ASCII code, was: '$value'"
    }
  }

  override fun toString(): String = value

  companion object {
    val VND: CurrencyCode = CurrencyCode("VND")
    val DEFAULT: CurrencyCode = VND

    fun of(raw: String): CurrencyCode {
      val trimmed = raw.trim()
      require(trimmed.length == 3) {
        "CurrencyCode must be exactly 3 alphabetic characters, was: '$raw'"
      }
      val canonical = buildString(3) {
        for (ch in trimmed) {
          when (ch) {
            in 'A'..'Z' -> append(ch)
            in 'a'..'z' -> append((ch.code - ('a'.code - 'A'.code)).toChar())
            else -> throw IllegalArgumentException(
              "CurrencyCode must contain only ASCII letters A-Z, was: '$raw'"
            )
          }
        }
      }
      return CurrencyCode(canonical)
    }

    operator fun invoke(raw: String): CurrencyCode = of(raw)

    private fun isCanonicalUppercaseAsciiCode(code: String): Boolean =
      code.length == 3 && code.all { it in 'A'..'Z' }
  }
}
