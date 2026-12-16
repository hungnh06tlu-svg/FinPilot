package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.SpaceRef
import com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationException
import com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationGuard
import com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationViolationReason
import com.hungnh06tlu.finpilot.domain.isolation.SpaceOwned
import com.hungnh06tlu.finpilot.domain.model.SpaceId

/**
 * Application-layer bridge translating Domain [SpaceIsolationGuard] checks into
 * structured [AppResult] / [AppError] failures without duplicating [SpaceId] or [AppError].
 */
object PortSpaceGuard {

  fun verifySpaceOwnership(
    expectedSpaceId: SpaceId,
    record: SpaceOwned?,
    resourceLabel: String = "record",
  ): AppResult<SpaceId> =
    try {
      AppResult.Success(SpaceIsolationGuard.requireOwnedBySpace(expectedSpaceId, record, resourceLabel))
    } catch (ex: SpaceIsolationException) {
      AppResult.Failure(ex.toAppError())
    }

  fun <T : SpaceOwned> verifyAllOwnedBySpace(
    expectedSpaceId: SpaceId,
    records: Iterable<T>,
    resourceLabel: String = "records",
  ): AppResult<SpaceId> =
    try {
      AppResult.Success(SpaceIsolationGuard.requireAllOwnedBySpace(expectedSpaceId, records, resourceLabel))
    } catch (ex: SpaceIsolationException) {
      AppResult.Failure(ex.toAppError())
    }

  fun verifySameSpace(
    expectedSpaceId: SpaceId,
    actualSpaceId: SpaceId?,
    resourceLabel: String = "record",
  ): AppResult<SpaceId> =
    try {
      AppResult.Success(SpaceIsolationGuard.requireSameSpace(expectedSpaceId, actualSpaceId, resourceLabel))
    } catch (ex: SpaceIsolationException) {
      AppResult.Failure(ex.toAppError())
    }
}

fun SpaceIsolationException.toAppError(): AppError {
  val msg = message ?: "Space isolation check failed."
  return when (reason) {
    SpaceIsolationViolationReason.CROSS_SPACE_MISMATCH -> {
      val expected = expectedSpaceId
      if (expected != null) {
        AppError.CrossSpaceViolation(
          expectedSpace = SpaceRef(expected.value),
          actualSpace = actualSpaceId?.let { SpaceRef(it.value) },
          message = msg,
        )
      } else {
        AppError.ValidationError(field = "spaceId", message = msg)
      }
    }
    SpaceIsolationViolationReason.MISSING_SPACE_ID,
    SpaceIsolationViolationReason.INVALID_SPACE_ID -> {
      AppError.ValidationError(field = "spaceId", message = msg)
    }
  }
}
