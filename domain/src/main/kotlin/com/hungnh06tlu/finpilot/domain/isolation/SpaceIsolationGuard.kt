package com.hungnh06tlu.finpilot.domain.isolation

import com.hungnh06tlu.finpilot.domain.model.SpaceId

/**
 * Marker interface for Domain/Application records that belong to exactly one FinPilot Space
 * (`FINANCIAL_RULES.md` §2, `ADR-001`).
 */
interface SpaceOwned {
  val spaceId: SpaceId
}

/**
 * Deterministic failure reasons for Space Isolation verification.
 */
enum class SpaceIsolationViolationReason {
  MISSING_SPACE_ID,
  INVALID_SPACE_ID,
  CROSS_SPACE_MISMATCH,
}

/**
 * Pure Domain exception raised when a Space-scoped invariant or ownership boundary is violated.
 */
class SpaceIsolationException(
  val reason: SpaceIsolationViolationReason,
  val expectedSpaceId: SpaceId? = null,
  val actualSpaceId: SpaceId? = null,
  val resourceLabel: String? = null,
  message: String,
  cause: Throwable? = null,
) : IllegalStateException(message, cause)

/**
 * Reusable pure Kotlin guard enforcing single-Space isolation (`FINANCIAL_RULES.md` §2).
 *
 * Ensures that Space-scoped operations and repository boundaries never silently fall back
 * to unscoped cross-Space queries and deterministically reject missing, malformed, or
 * mismatched Space identifiers before any mutation.
 */
object SpaceIsolationGuard {

  fun requireValidSpaceId(
    rawSpaceId: String?,
    resourceLabel: String = "operation",
  ): SpaceId {
    if (rawSpaceId == null) {
      throw SpaceIsolationException(
        reason = SpaceIsolationViolationReason.MISSING_SPACE_ID,
        resourceLabel = resourceLabel,
        message = "Missing required SpaceId for $resourceLabel.",
      )
    }
    return try {
      SpaceId(rawSpaceId)
    } catch (ex: IllegalArgumentException) {
      throw SpaceIsolationException(
        reason = SpaceIsolationViolationReason.INVALID_SPACE_ID,
        resourceLabel = resourceLabel,
        message = "Invalid SpaceId for $resourceLabel: ${ex.message}",
        cause = ex,
      )
    }
  }

  fun requirePresentSpaceId(
    spaceId: SpaceId?,
    resourceLabel: String = "operation",
  ): SpaceId {
    if (spaceId == null) {
      throw SpaceIsolationException(
        reason = SpaceIsolationViolationReason.MISSING_SPACE_ID,
        resourceLabel = resourceLabel,
        message = "Missing required SpaceId for $resourceLabel.",
      )
    }
    return requireValidSpaceId(spaceId.value, resourceLabel)
  }

  fun requireSameSpace(
    expectedSpaceId: SpaceId,
    actualSpaceId: SpaceId?,
    resourceLabel: String = "record",
  ): SpaceId {
    val validExpected = requirePresentSpaceId(expectedSpaceId, "expected $resourceLabel")
    if (actualSpaceId == null) {
      throw SpaceIsolationException(
        reason = SpaceIsolationViolationReason.MISSING_SPACE_ID,
        expectedSpaceId = validExpected,
        actualSpaceId = null,
        resourceLabel = resourceLabel,
        message = "Missing SpaceId on $resourceLabel; expected '$validExpected'.",
      )
    }
    val validActual = requireValidSpaceId(actualSpaceId.value, "actual $resourceLabel")
    if (validExpected != validActual) {
      throw SpaceIsolationException(
        reason = SpaceIsolationViolationReason.CROSS_SPACE_MISMATCH,
        expectedSpaceId = validExpected,
        actualSpaceId = validActual,
        resourceLabel = resourceLabel,
        message =
          "Cross-Space isolation violation on $resourceLabel: expected '$validExpected' but found '$validActual'.",
      )
    }
    return validExpected
  }

  fun requireOwnedBySpace(
    expectedSpaceId: SpaceId,
    record: SpaceOwned?,
    resourceLabel: String = "record",
  ): SpaceId = requireSameSpace(expectedSpaceId, record?.spaceId, resourceLabel)

  fun <T : SpaceOwned> requireAllOwnedBySpace(
    expectedSpaceId: SpaceId,
    records: Iterable<T>,
    resourceLabel: String = "records",
  ): SpaceId {
    val validExpected = requirePresentSpaceId(expectedSpaceId, "expected $resourceLabel")
    for (record in records) {
      requireOwnedBySpace(validExpected, record, resourceLabel)
    }
    return validExpected
  }

  fun requireSameSpaceForAll(
    expectedSpaceId: SpaceId,
    actualSpaceIds: Iterable<SpaceId?>,
    resourceLabel: String = "references",
  ): SpaceId {
    val validExpected = requirePresentSpaceId(expectedSpaceId, "expected $resourceLabel")
    for (actualSpaceId in actualSpaceIds) {
      requireSameSpace(validExpected, actualSpaceId, resourceLabel)
    }
    return validExpected
  }

  fun isSameSpace(
    expectedSpaceId: SpaceId,
    actualSpaceId: SpaceId?,
  ): Boolean = actualSpaceId != null && expectedSpaceId == actualSpaceId
}
