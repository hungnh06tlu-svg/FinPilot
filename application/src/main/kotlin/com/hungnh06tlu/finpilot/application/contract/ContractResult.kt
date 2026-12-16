package com.hungnh06tlu.finpilot.application.contract

/**
 * Explicit outcome wrapper for all Application API / UI Contract operations (`ADR-014`).
 */
sealed interface AppResult<out T> {
  data class Success<out T>(val data: T) : AppResult<T>

  data class Failure(val error: AppError) : AppResult<Nothing>

  val isSuccess: Boolean
    get() = this is Success

  val isFailure: Boolean
    get() = this is Failure

  fun getOrNull(): T? = (this as? Success)?.data

  fun errorOrNull(): AppError? = (this as? Failure)?.error
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> =
  when (this) {
    is AppResult.Success -> AppResult.Success(transform(data))
    is AppResult.Failure -> this
  }

enum class ResourceKind {
  SPACE,
  ACCOUNT,
  CATEGORY,
  TRANSACTION,
  BACKUP,
}

enum class AuthFailureReason {
  NOT_SIGNED_IN,
  DRIVE_SCOPE_MISSING,
  ACCOUNT_MISMATCH,
  SESSION_EXPIRED,
}

enum class ConflictReason {
  REMOTE_REVISION_MISMATCH,
  DUPLICATE_CLIENT_OPERATION,
  INVALID_STATE_TRANSITION,
  SCHEMA_VERSION_TOO_NEW,
  QUOTA_EXCEEDED,
}

enum class AvailabilityReason {
  NETWORK_UNAVAILABLE,
  RATE_LIMITED,
  SERVICE_TEMPORARILY_UNAVAILABLE,
}

/**
 * Structured, UI-safe Application error hierarchy hiding raw Infrastructure/Drive exceptions (`ADR-015`).
 */
sealed interface AppError {
  val code: String
  val message: String

  data class ValidationError(
    val field: String?,
    override val message: String,
    override val code: String = "VALIDATION_ERROR",
  ) : AppError

  data class CrossSpaceViolation(
    val expectedSpace: SpaceRef,
    val actualSpace: SpaceRef?,
    override val message: String,
    override val code: String = "CROSS_SPACE_VIOLATION",
  ) : AppError

  data class NotFoundError(
    val resourceType: ResourceKind,
    val resourceId: String,
    override val message: String,
    override val code: String = "NOT_FOUND",
  ) : AppError

  data class AuthorizationError(
    val reason: AuthFailureReason,
    override val message: String,
    override val code: String = "AUTHORIZATION_ERROR",
  ) : AppError

  data class ConflictError(
    val spaceRef: SpaceRef?,
    val reason: ConflictReason,
    override val message: String,
    override val code: String = "CONFLICT_ERROR",
  ) : AppError

  data class UnavailableError(
    val reason: AvailabilityReason,
    override val message: String,
    override val code: String = "UNAVAILABLE",
  ) : AppError

  data class UnexpectedError(
    override val message: String,
    override val code: String = "UNEXPECTED_ERROR",
  ) : AppError
}
