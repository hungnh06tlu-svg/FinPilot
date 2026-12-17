package com.hungnh06tlu.finpilot.application.service

import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.ConnectionStatusDto
import com.hungnh06tlu.finpilot.application.contract.SessionSyncContract
import com.hungnh06tlu.finpilot.application.contract.SyncHealthStatus
import com.hungnh06tlu.finpilot.application.contract.map
import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.AuthSessionSnapshot
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus

/**
 * Application-layer implementation of [SessionSyncContract] orchestrating [AuthGateway]
 * and mapping internal session port snapshots to Presentation-safe [ConnectionStatusDto] models
 * without exposing tokens, port models, or Infrastructure adapters (`ADR-014`, `ADR-015`).
 */
class SessionAuthApplicationService(
  private val authGateway: AuthGateway,
) : SessionSyncContract {

  override suspend fun getConnectionStatus(): AppResult<ConnectionStatusDto> =
    authGateway.getCurrentSession().map(::mapSnapshotToDto)

  override suspend fun verifyAccountSession(): AppResult<ConnectionStatusDto> =
    authGateway.verifyAccountMatch().map(::mapSnapshotToDto)

  override suspend fun requestGoogleSignIn(): AppResult<ConnectionStatusDto> =
    authGateway.requestSignIn().map(::mapSnapshotToDto)

  override suspend fun requestDriveAppDataAuthorization(): AppResult<ConnectionStatusDto> =
    authGateway.requestDriveAppDataScope().map(::mapSnapshotToDto)

  override suspend fun signOutSession(): AppResult<ConnectionStatusDto> =
    when (val signOutResult = authGateway.signOut()) {
      is AppResult.Success -> getConnectionStatus()
      is AppResult.Failure -> signOutResult
    }

  internal fun mapSnapshotToDto(snapshot: AuthSessionSnapshot): ConnectionStatusDto {
    val isSignedIn = snapshot.signedInAccount != null
    val isDriveScopeGranted = snapshot.driveScopeStatus == DriveScopeStatus.GRANTED
    val isAccountMatchVerified = snapshot.isReadyForDriveIo

    val syncStatus =
      when {
        !isSignedIn -> SyncHealthStatus.IDLE
        snapshot.accountMatchStatus == AccountMatchStatus.MISMATCH ->
          SyncHealthStatus.ACCOUNT_MISMATCH
        snapshot.driveScopeStatus != DriveScopeStatus.GRANTED ->
          SyncHealthStatus.DRIVE_PERMISSION_REQUIRED
        isAccountMatchVerified -> SyncHealthStatus.IDLE
        else -> SyncHealthStatus.ERROR
      }

    val displayLabel =
      snapshot.signedInAccount?.let { account ->
        account.email?.takeIf { it.isNotBlank() }
          ?: account.displayName?.takeIf { it.isNotBlank() }
      }

    return ConnectionStatusDto(
      isSignedIn = isSignedIn,
      isDriveScopeGranted = isDriveScopeGranted,
      isAccountMatchVerified = isAccountMatchVerified,
      accountDisplayLabel = displayLabel,
      syncStatus = syncStatus,
      pendingOperationsCount = 0,
      activeSpaceRef = null,
      lastSyncedEpochMillis = null,
    )
  }
}
