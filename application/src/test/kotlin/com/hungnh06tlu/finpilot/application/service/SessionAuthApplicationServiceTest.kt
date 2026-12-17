package com.hungnh06tlu.finpilot.application.service

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.contract.SyncHealthStatus
import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.AuthSessionSnapshot
import com.hungnh06tlu.finpilot.application.port.AuthenticatedAccount
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAuthApplicationServiceTest {

  private fun <T> runSuspend(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(
      object : Continuation<T> {
        override val context = EmptyCoroutineContext

        override fun resumeWith(result: Result<T>) {
          outcome = result
        }
      },
    )
    return outcome!!.getOrThrow()
  }

  @Test
  fun mapsSignInDriveConsentMatchAndMismatchIntoPresentationSafeDtos() {
    val gateway = FakeAuthGateway()
    val service = SessionAuthApplicationService(gateway)

    val initial = runSuspend { service.getConnectionStatus() }.getOrNull()!!
    assertFalse(initial.isSignedIn)
    assertFalse(initial.isDriveScopeGranted)
    assertFalse(initial.isAccountMatchVerified)
    assertNull(initial.accountDisplayLabel)
    assertEquals(SyncHealthStatus.IDLE, initial.syncStatus)

    val afterSignIn = runSuspend { service.requestGoogleSignIn() }.getOrNull()!!
    assertTrue(afterSignIn.isSignedIn)
    assertFalse(afterSignIn.isDriveScopeGranted)
    assertFalse(afterSignIn.isAccountMatchVerified)
    assertEquals("owner@example.com", afterSignIn.accountDisplayLabel)
    assertEquals(SyncHealthStatus.DRIVE_PERMISSION_REQUIRED, afterSignIn.syncStatus)

    val afterDriveGrant = runSuspend { service.requestDriveAppDataAuthorization() }.getOrNull()!!
    assertTrue(afterDriveGrant.isSignedIn)
    assertTrue(afterDriveGrant.isDriveScopeGranted)
    assertTrue(afterDriveGrant.isAccountMatchVerified)
    assertEquals(SyncHealthStatus.IDLE, afterDriveGrant.syncStatus)

    gateway.simulateMismatch = true
    val afterMismatch = runSuspend { service.verifyAccountSession() }.getOrNull()!!
    assertTrue(afterMismatch.isSignedIn)
    assertTrue(afterMismatch.isDriveScopeGranted)
    assertFalse(afterMismatch.isAccountMatchVerified)
    assertEquals(SyncHealthStatus.ACCOUNT_MISMATCH, afterMismatch.syncStatus)
  }

  @Test
  fun signOutPropagatesCredentialClearFailureTruthfully() {
    val gateway = FakeAuthGateway(failSignOut = true)
    val service = SessionAuthApplicationService(gateway)

    runSuspend { service.requestGoogleSignIn() }
    val signOutResult = runSuspend { service.signOutSession() }
    assertTrue(signOutResult.isFailure)
    val error = signOutResult.errorOrNull() as AppError.UnexpectedError
    assertEquals("CREDENTIAL_CLEAR_FAILED", error.code)

    // Session status after signOut failure reflects wiped local snapshot cleanly.
    val statusAfter = runSuspend { service.getConnectionStatus() }.getOrNull()!!
    assertFalse(statusAfter.isSignedIn)
    assertFalse(statusAfter.isAccountMatchVerified)
  }

  @Test
  fun propagatesGatewayValidationErrorWithoutExposingInfrastructure() {
    val gateway = FakeAuthGateway(failSignInValidation = true)
    val service = SessionAuthApplicationService(gateway)

    val result = runSuspend { service.requestGoogleSignIn() }
    assertTrue(result.isFailure)
    val error = result.errorOrNull() as AppError.ValidationError
    assertEquals("serverClientId", error.field)
  }

  private class FakeAuthGateway(
    private val failSignOut: Boolean = false,
    private val failSignInValidation: Boolean = false,
  ) : AuthGateway {
    var simulateMismatch: Boolean = false
    private var snapshot =
      AuthSessionSnapshot(
        signedInAccount = null,
        driveScopeStatus = DriveScopeStatus.MISSING,
        driveAccountId = null,
        accountMatchStatus = AccountMatchStatus.NOT_SIGNED_IN,
        driveAccountEmail = null,
      )

    override suspend fun getCurrentSession(): AppResult<AuthSessionSnapshot> =
      AppResult.Success(snapshot)

    override suspend fun verifyAccountMatch(): AppResult<AuthSessionSnapshot> {
      if (snapshot.signedInAccount == null) return AppResult.Success(snapshot)
      snapshot =
        if (simulateMismatch) {
          snapshot.copy(
            driveAccountId = "perm-other",
            driveAccountEmail = "other@example.com",
            accountMatchStatus = AccountMatchStatus.MISMATCH,
          )
        } else {
          snapshot
        }
      return AppResult.Success(snapshot)
    }

    override suspend fun requestSignIn(): AppResult<AuthSessionSnapshot> {
      if (failSignInValidation) {
        return AppResult.Failure(
          AppError.ValidationError("serverClientId", "Google OAuth Web Client ID is not configured."),
        )
      }
      snapshot =
        AuthSessionSnapshot(
          signedInAccount = AuthenticatedAccount("sub-1", "owner@example.com", "Owner"),
          driveScopeStatus = DriveScopeStatus.MISSING,
          driveAccountId = null,
          accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
          driveAccountEmail = null,
        )
      return AppResult.Success(snapshot)
    }

    override suspend fun requestDriveAppDataScope(): AppResult<AuthSessionSnapshot> {
      val current =
        snapshot.signedInAccount
          ?: return AppResult.Failure(
            AppError.AuthorizationError(AuthFailureReason.NOT_SIGNED_IN, "Sign in required."),
          )
      snapshot =
        snapshot.copy(
          signedInAccount = current,
          driveScopeStatus = DriveScopeStatus.GRANTED,
          driveAccountId = "perm-owner",
          driveAccountEmail = "owner@example.com",
          accountMatchStatus = AccountMatchStatus.MATCHED,
        )
      return AppResult.Success(snapshot)
    }

    override suspend fun signOut(): AppResult<Unit> {
      snapshot =
        AuthSessionSnapshot(
          signedInAccount = null,
          driveScopeStatus = DriveScopeStatus.MISSING,
          driveAccountId = null,
          accountMatchStatus = AccountMatchStatus.NOT_SIGNED_IN,
          driveAccountEmail = null,
        )
      return if (failSignOut) {
        AppResult.Failure(AppError.UnexpectedError(code = "CREDENTIAL_CLEAR_FAILED", message = "Clear failed."))
      } else {
        AppResult.Success(Unit)
      }
    }
  }
}
