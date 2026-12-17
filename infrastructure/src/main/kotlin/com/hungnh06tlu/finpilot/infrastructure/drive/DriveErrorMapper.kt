package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.contract.AvailabilityReason
import com.hungnh06tlu.finpilot.application.contract.ConflictReason
import com.hungnh06tlu.finpilot.application.contract.ResourceKind
import com.hungnh06tlu.finpilot.application.contract.SpaceRef

internal object DriveErrorMapper {

  fun mapApiFailure(
    outcome: DriveApiOutcome<*>,
    resourceKind: ResourceKind,
    resourceId: String,
    spaceRef: SpaceRef? = null,
  ): AppError =
    when (outcome) {
      is DriveApiOutcome.HttpError -> mapHttpError(outcome, resourceKind, resourceId, spaceRef)
      is DriveApiOutcome.NetworkError ->
        AppError.UnavailableError(
          reason = AvailabilityReason.NETWORK_UNAVAILABLE,
          message = outcome.message,
        )
      is DriveApiOutcome.ProtocolError ->
        AppError.UnexpectedError(
          code = "DRIVE_PROTOCOL_ERROR",
          message = outcome.message,
        )
      is DriveApiOutcome.Success ->
        AppError.UnexpectedError(message = "Unexpected success outcome passed to error mapper.")
    }

  private fun mapHttpError(
    error: DriveApiOutcome.HttpError,
    resourceKind: ResourceKind,
    resourceId: String,
    spaceRef: SpaceRef?,
  ): AppError =
    when (error.httpCode) {
      400 ->
        AppError.ValidationError(
          field = "driveRequest",
          message = error.message,
        )
      401 ->
        AppError.AuthorizationError(
          reason = AuthFailureReason.SESSION_EXPIRED,
          message = "Google Drive authorization expired or invalid (HTTP 401).",
        )
      403 ->
        when (error.errorReason) {
          "userRateLimitExceeded",
          "rateLimitExceeded", ->
            AppError.UnavailableError(
              reason = AvailabilityReason.RATE_LIMITED,
              message = "Google Drive API rate limit exceeded (HTTP 403).",
            )
          "storageQuotaExceeded",
          "quotaExceeded", ->
            AppError.ConflictError(
              spaceRef = spaceRef,
              reason = ConflictReason.QUOTA_EXCEEDED,
              message = "Google Drive storage quota exceeded (HTTP 403).",
            )
          else ->
            AppError.AuthorizationError(
              reason = AuthFailureReason.DRIVE_SCOPE_MISSING,
              message = "Google Drive AppData access forbidden or scope insufficient (HTTP 403).",
            )
        }
      404 ->
        AppError.NotFoundError(
          resourceType = resourceKind,
          resourceId = resourceId,
          message = "Google Drive AppData resource '$resourceId' was not found (HTTP 404).",
        )
      409,
      412, ->
        AppError.ConflictError(
          spaceRef = spaceRef,
          reason = ConflictReason.REMOTE_REVISION_MISMATCH,
          message = "Remote Google Drive resource conflict or precondition mismatch (HTTP ${error.httpCode}).",
        )
      429 ->
        AppError.UnavailableError(
          reason = AvailabilityReason.RATE_LIMITED,
          message = "Google Drive API rate limit exceeded (HTTP 429).",
        )
      in 500..599 ->
        AppError.UnavailableError(
          reason = AvailabilityReason.SERVICE_TEMPORARILY_UNAVAILABLE,
          message = "Google Drive service temporarily unavailable (HTTP ${error.httpCode}).",
        )
      else ->
        AppError.UnexpectedError(
          code = "DRIVE_HTTP_${error.httpCode}",
          message = error.message,
        )
    }
}
