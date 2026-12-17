package com.hungnh06tlu.finpilot.infrastructure.auth

import android.content.Context
import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialResponse
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.contract.AvailabilityReason
import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.AuthenticatedAccount
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleAuthGatewayAndMatchGuardTest {

  private val nowSeconds = 1_765_900_000L
  private val testClientId = "test-web-client.apps.googleusercontent.com"
  private val primaryKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-gateway-1")
  private val attackerKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-gateway-1")

  @Test
  fun signInSuccessExtractsIdentityAndKeepsDriveScopeSeparate() = runTest {
    val logs = mutableListOf<String>()
    val fakeCredential = FakeCredentialManagerAdapter()
    val fakeDriveAuth = FakeDriveAuthorizationAdapter()
    val fakeDriveAbout = FakeDriveAboutApiClient()
    val gateway = createGateway(fakeCredential, fakeDriveAuth, fakeDriveAbout, logs)

    fakeCredential.nextSignInResult =
      SignInCredentialResult.Success(
        idToken = buildIdToken(sub = "google-sub-123", email = "Owner@Gmail.com", emailVerified = true, name = "Owner Name", nonce = "fixed-nonce"),
      )

    val initialSession = gateway.getCurrentSession().getOrNull()!!
    assertNull(initialSession.signedInAccount)
    assertEquals(AccountMatchStatus.NOT_SIGNED_IN, initialSession.accountMatchStatus)
    assertEquals(DriveScopeStatus.MISSING, initialSession.driveScopeStatus)
    assertFalse(initialSession.isReadyForDriveIo)

    val signInRes = gateway.requestSignIn()
    assertTrue(signInRes.isSuccess)
    val signedIn = signInRes.getOrNull()!!
    assertEquals("google-sub-123", signedIn.signedInAccount?.accountId)
    assertEquals("Owner@Gmail.com", signedIn.signedInAccount?.email)
    assertEquals("Owner Name", signedIn.signedInAccount?.displayName)
    assertEquals(DriveScopeStatus.MISSING, signedIn.driveScopeStatus)
    assertEquals(AccountMatchStatus.DRIVE_SCOPE_MISSING, signedIn.accountMatchStatus)
    assertFalse(signedIn.isReadyForDriveIo)
    assertEquals(0, fakeDriveAuth.callCount)
    assertTrue(gateway.isSessionCacheWriteBlocked())

    // Drive I/O MUST be blocked before separate Drive scope & positive match verification.
    val blockedToken = gateway.requireAuthorizedAccessToken()
    assertTrue(blockedToken.isFailure)
    val err = blockedToken.errorOrNull() as AppError.AuthorizationError
    assertEquals(AuthFailureReason.DRIVE_SCOPE_MISSING, err.reason)
  }

  @Test
  fun invalidForgedOrUnverifiedSignatureIdTokenNeverEstablishesSessionOrEnablesDriveIo() = runTest {
    val fakeCredential = FakeCredentialManagerAdapter()
    val fakeDriveAuth = FakeDriveAuthorizationAdapter()
    val fakeDriveAbout = FakeDriveAboutApiClient()
    val jwksHealthy = AtomicBoolean(true)
    val gateway =
      createGateway(
        credentialAdapter = fakeCredential,
        driveAuthAdapter = fakeDriveAuth,
        driveAboutApiClient = fakeDriveAbout,
        jwksHealthy = jwksHealthy,
      )

    // 1. Forged RSA key signature claiming email_verified=true
    val forgedToken =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        signingKey = attackerKey,
        claims =
          TestGoogleRsaKeyFixtures.googleClaims(
            nowSeconds = nowSeconds,
            subject = "forged-sub",
            audience = testClientId,
            nonce = "fixed-nonce",
            email = "victim@gmail.com",
            emailVerified = true,
          ),
      )
    fakeCredential.nextSignInResult = SignInCredentialResult.Success(idToken = forgedToken)
    val forgedResult = gateway.requestSignIn()
    assertTrue(forgedResult.isFailure)
    assertTrue(forgedResult.errorOrNull() is AppError.ValidationError)
    assertNull(gateway.getCurrentSession().getOrNull()?.signedInAccount)
    assertTrue(gateway.isSessionCacheWriteBlocked())
    assertTrue(gateway.requestDriveAppDataScope().isFailure)
    assertTrue(gateway.requireAuthorizedAccessToken().isFailure)

    // 2. HS256 algorithm confusion token
    val hs256Token =
      TestGoogleRsaKeyFixtures.signHs256Jwt(
        secretBytes = ByteArray(32) { 7 },
        kid = primaryKey.kid,
        claims =
          TestGoogleRsaKeyFixtures.googleClaims(
            nowSeconds = nowSeconds,
            audience = testClientId,
            nonce = "fixed-nonce",
          ),
      )
    fakeCredential.nextSignInResult = SignInCredentialResult.Success(idToken = hs256Token)
    assertTrue(gateway.requestSignIn().errorOrNull() is AppError.ValidationError)
    assertNull(gateway.getCurrentSession().getOrNull()?.signedInAccount)

    // 3a. Valid token with rotated unknown kid when JWKS endpoint fails -> fail closed, no session
    jwksHealthy.set(false)
    val rotatedKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-rotated-unavailable")
    val rotatedToken =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        signingKey = rotatedKey,
        claims =
          TestGoogleRsaKeyFixtures.googleClaims(
            nowSeconds = nowSeconds,
            subject = "sub-real",
            audience = testClientId,
            nonce = "fixed-nonce",
            email = "alice@gmail.com",
            emailVerified = true,
          ),
      )
    fakeCredential.nextSignInResult = SignInCredentialResult.Success(idToken = rotatedToken)
    assertTrue(gateway.requestSignIn().errorOrNull() is AppError.ValidationError)
    assertNull(gateway.getCurrentSession().getOrNull()?.signedInAccount)
    assertTrue(gateway.isSessionCacheWriteBlocked())

    // 3b. Valid primary token on cold-cache gateway when JWKS endpoint fails -> fail closed
    val coldOutageGateway =
      createGateway(
        credentialAdapter = fakeCredential,
        driveAuthAdapter = fakeDriveAuth,
        driveAboutApiClient = fakeDriveAbout,
        jwksHealthy = AtomicBoolean(false),
      )
    val realToken = buildIdToken("sub-real", "alice@gmail.com", true, "Alice", "fixed-nonce")
    fakeCredential.nextSignInResult = SignInCredentialResult.Success(idToken = realToken)
    assertTrue(coldOutageGateway.requestSignIn().errorOrNull() is AppError.ValidationError)
    assertNull(coldOutageGateway.getCurrentSession().getOrNull()?.signedInAccount)
    assertTrue(coldOutageGateway.isSessionCacheWriteBlocked())
  }

  @Test
  fun signInCancellationAndFailuresReturnStructuredErrorsAndLeaveNoSession() = runTest {
    val fakeCredential = FakeCredentialManagerAdapter()
    val gateway = createGateway(fakeCredential, FakeDriveAuthorizationAdapter(), FakeDriveAboutApiClient())

    fakeCredential.nextSignInResult = SignInCredentialResult.Cancelled("User cancelled")
    val cancelled = gateway.requestSignIn()
    assertTrue(cancelled.isFailure)
    assertEquals(AuthFailureReason.NOT_SIGNED_IN, (cancelled.errorOrNull() as AppError.AuthorizationError).reason)

    fakeCredential.nextSignInResult = SignInCredentialResult.NoCredential("No Google accounts")
    val noCred = gateway.requestSignIn()
    assertTrue(noCred.isFailure)
    assertEquals(AuthFailureReason.NOT_SIGNED_IN, (noCred.errorOrNull() as AppError.AuthorizationError).reason)

    fakeCredential.nextSignInResult = SignInCredentialResult.NetworkOrTransientError("Offline")
    val network = gateway.requestSignIn()
    assertTrue(network.isFailure)
    assertEquals(AvailabilityReason.NETWORK_UNAVAILABLE, (network.errorOrNull() as AppError.UnavailableError).reason)

    fakeCredential.nextSignInResult = SignInCredentialResult.Success(idToken = "bad.jwt")
    val invalidJwt = gateway.requestSignIn()
    assertTrue(invalidJwt.isFailure)
    assertTrue(invalidJwt.errorOrNull() is AppError.ValidationError)

    val unconfiguredGateway =
      GoogleAuthGateway(
        config = GoogleAuthConfig(serverClientId = ""),
        credentialManagerAdapter = fakeCredential,
        driveAuthorizationAdapter = FakeDriveAuthorizationAdapter(),
        driveAboutApiClient = FakeDriveAboutApiClient(),
      )
    assertTrue(unconfiguredGateway.requestSignIn().errorOrNull() is AppError.ValidationError)
    assertNull(gateway.getCurrentSession().getOrNull()?.signedInAccount)
  }

  @Test
  fun separateDriveGrantAndVerifiedEmailMatchEnablesDriveIoEvenWhenSubDiffersFromPermissionId() = runTest {
    val fakeCredential = FakeCredentialManagerAdapter()
    val fakeDriveAuth = FakeDriveAuthorizationAdapter()
    val fakeDriveAbout = FakeDriveAboutApiClient()
    val logs = mutableListOf<String>()
    val gateway = createGateway(fakeCredential, fakeDriveAuth, fakeDriveAbout, logs)

    val rawIdToken = buildIdToken(sub = "openid-sub-111", email = "Alice@Example.com", emailVerified = true, name = "Alice", nonce = "fixed-nonce")
    val rawAccessToken = "ya29.secret-drive-access-token"
    fakeCredential.nextSignInResult = SignInCredentialResult.Success(rawIdToken)
    fakeDriveAuth.nextResult =
      DriveScopeAuthResult.Granted(
        accessToken = rawAccessToken,
        grantedScopes = setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE),
      )
    fakeDriveAbout.nextResult =
      DriveAboutLookupResult.Success(
        DriveAboutUser(
          emailAddress = "alice@example.com",
          displayName = "Alice Drive",
          permissionId = "drive-perm-999",
        ),
      )

    assertTrue(gateway.requestSignIn().isSuccess)
    val driveResult = gateway.requestDriveAppDataScope()
    assertTrue(driveResult.isSuccess)

    val snapshot = driveResult.getOrNull()!!
    assertEquals(DriveScopeStatus.GRANTED, snapshot.driveScopeStatus)
    assertEquals(AccountMatchStatus.MATCHED, snapshot.accountMatchStatus)
    assertEquals("openid-sub-111", snapshot.signedInAccount?.accountId)
    assertEquals("drive-perm-999", snapshot.driveAccountId)
    assertEquals("alice@example.com", snapshot.driveAccountEmail)
    assertTrue(snapshot.isReadyForDriveIo)
    assertFalse(gateway.isSessionCacheWriteBlocked())
    assertEquals("Alice@Example.com", fakeDriveAuth.lastAccountHint)

    val tokenResult = gateway.requireAuthorizedAccessToken()
    assertTrue(tokenResult.isSuccess)
    assertEquals(rawAccessToken, tokenResult.getOrNull())

    // Ensure raw tokens never appear in logs or snapshot strings.
    val logDump = logs.joinToString("\n")
    assertFalse(logDump.contains(rawIdToken))
    assertFalse(logDump.contains(rawAccessToken))
    assertFalse(snapshot.toString().contains(rawIdToken))
    assertFalse(snapshot.toString().contains(rawAccessToken))
  }

  @Test
  fun accountMismatchAndAccountSwitchBlockDriveIoAndWipePriorDriveTokens() = runTest {
    val fakeCredential = FakeCredentialManagerAdapter()
    val fakeDriveAuth = FakeDriveAuthorizationAdapter()
    val fakeDriveAbout = FakeDriveAboutApiClient()
    val gateway = createGateway(fakeCredential, fakeDriveAuth, fakeDriveAbout)

    fakeCredential.nextSignInResult =
      SignInCredentialResult.Success(
        buildIdToken(sub = "sub-alice", email = "alice@gmail.com", emailVerified = true, name = "Alice", nonce = "fixed-nonce"),
      )
    assertTrue(gateway.requestSignIn().isSuccess)

    // User picks a DIFFERENT Drive account ("bob@gmail.com") in Drive consent.
    fakeDriveAuth.nextResult =
      DriveScopeAuthResult.Granted(
        accessToken = "ya29.wrong-account-token",
        grantedScopes = setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE),
      )
    fakeDriveAbout.nextResult =
      DriveAboutLookupResult.Success(
        DriveAboutUser(emailAddress = "bob@gmail.com", displayName = "Bob", permissionId = "perm-bob"),
      )

    val mismatchSnapshot = gateway.requestDriveAppDataScope().getOrNull()!!
    assertEquals(AccountMatchStatus.MISMATCH, mismatchSnapshot.accountMatchStatus)
    assertFalse(mismatchSnapshot.isReadyForDriveIo)
    assertTrue(gateway.isSessionCacheWriteBlocked())

    // Drive I/O MUST be blocked and token wiped.
    val blocked = gateway.requireAuthorizedAccessToken()
    assertTrue(blocked.isFailure)
    assertEquals(AuthFailureReason.ACCOUNT_MISMATCH, (blocked.errorOrNull() as AppError.AuthorizationError).reason)

    // Re-authorization flow with matching account recovers cleanly.
    fakeDriveAuth.nextResult =
      DriveScopeAuthResult.Granted(
        accessToken = "ya29.alice-matching-token",
        grantedScopes = setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE),
      )
    fakeDriveAbout.nextResult =
      DriveAboutLookupResult.Success(
        DriveAboutUser(emailAddress = "alice@gmail.com", displayName = "Alice", permissionId = "perm-alice"),
      )

    val recovered = gateway.requestDriveAppDataScope().getOrNull()!!
    assertEquals(AccountMatchStatus.MATCHED, recovered.accountMatchStatus)
    assertTrue(recovered.isReadyForDriveIo)
    assertFalse(gateway.isSessionCacheWriteBlocked())
    assertEquals("ya29.alice-matching-token", gateway.requireAuthorizedAccessToken().getOrNull())

    // Switching signed-in account wipes Alice's Drive authorization and blocks Drive I/O.
    fakeCredential.nextSignInResult =
      SignInCredentialResult.Success(
        buildIdToken(sub = "sub-carol", email = "carol@gmail.com", emailVerified = true, name = "Carol", nonce = "fixed-nonce"),
      )
    val switched = gateway.requestSignIn().getOrNull()!!
    assertEquals("sub-carol", switched.signedInAccount?.accountId)
    assertEquals(DriveScopeStatus.MISSING, switched.driveScopeStatus)
    assertEquals(AccountMatchStatus.DRIVE_SCOPE_MISSING, switched.accountMatchStatus)
    assertFalse(switched.isReadyForDriveIo)
    assertTrue(gateway.isSessionCacheWriteBlocked())
    assertTrue(gateway.requireAuthorizedAccessToken().isFailure)
  }

  @Test
  fun unverifiedEmailDriveUnavailableAndSubEqualsPermissionIdNeverAssumeMatch() = runTest {
    val fakeCredential = FakeCredentialManagerAdapter()
    val fakeDriveAuth = FakeDriveAuthorizationAdapter()
    val fakeDriveAbout = FakeDriveAboutApiClient()
    val gateway = createGateway(fakeCredential, fakeDriveAuth, fakeDriveAbout)

    // Case 1: email_verified = false even though email string looks equal.
    fakeCredential.nextSignInResult =
      SignInCredentialResult.Success(
        buildIdToken(sub = "shared-looking-id", email = "alice@gmail.com", emailVerified = false, name = "Alice", nonce = "fixed-nonce"),
      )
    assertTrue(gateway.requestSignIn().isSuccess)

    fakeDriveAuth.nextResult =
      DriveScopeAuthResult.Granted("ya29.token", setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE))
    fakeDriveAbout.nextResult =
      DriveAboutLookupResult.Success(
        DriveAboutUser(emailAddress = "alice@gmail.com", displayName = "Alice", permissionId = "shared-looking-id"),
      )

    val unverified = gateway.requestDriveAppDataScope().getOrNull()!!
    assertEquals(AccountMatchStatus.UNVERIFIED, unverified.accountMatchStatus)
    assertFalse(unverified.isReadyForDriveIo)
    assertTrue(gateway.isSessionCacheWriteBlocked())
    assertTrue(gateway.requireAuthorizedAccessToken().isFailure)

    // Case 2: Drive about.get unavailable -> UNVERIFIED, Drive I/O & cache writes blocked
    fakeCredential.nextSignInResult =
      SignInCredentialResult.Success(
        buildIdToken(sub = "sub-alice", email = "alice@gmail.com", emailVerified = true, name = "Alice", nonce = "fixed-nonce"),
      )
    assertTrue(gateway.requestSignIn().isSuccess)
    fakeDriveAbout.nextResult = DriveAboutLookupResult.NetworkOrTransientError("Drive about.get offline")
    val unavailable = gateway.requestDriveAppDataScope()
    assertTrue(unavailable.isFailure)
    assertEquals(AvailabilityReason.NETWORK_UNAVAILABLE, (unavailable.errorOrNull() as AppError.UnavailableError).reason)
    assertEquals(AccountMatchStatus.UNVERIFIED, gateway.getCurrentSession().getOrNull()?.accountMatchStatus)
    assertTrue(gateway.isSessionCacheWriteBlocked())
    assertTrue(gateway.requireAuthorizedAccessToken().isFailure)

    // Case 3: AccountMatchGuard directly refuses sub == permissionId when email is absent.
    val guardDecision =
      AccountMatchGuard.evaluate(
        signedInAccount = AuthenticatedAccount("same-value-123", email = null, displayName = "A"),
        signedInEmailVerified = true,
        driveScopeStatus = DriveScopeStatus.GRANTED,
        driveAboutUser = DriveAboutUser(emailAddress = null, displayName = "A", permissionId = "same-value-123"),
      )
    assertEquals(AccountMatchStatus.UNVERIFIED, guardDecision.status)
    assertFalse(guardDecision.isDriveIoAllowed)
    assertTrue(guardDecision.blockSessionCacheWrites)
  }

  @Test
  fun driveScopeDeniedRevokedAndSignOutTruthfullyReportErrorsAndWipeSensitiveState() = runTest {
    val logs = mutableListOf<String>()
    val fakeCredential = FakeCredentialManagerAdapter()
    val fakeDriveAuth = FakeDriveAuthorizationAdapter()
    val fakeDriveAbout = FakeDriveAboutApiClient()
    val gateway = createGateway(fakeCredential, fakeDriveAuth, fakeDriveAbout, logs)

    // Cannot request Drive scope before Sign-In.
    val beforeSignIn = gateway.requestDriveAppDataScope()
    assertEquals(AuthFailureReason.NOT_SIGNED_IN, (beforeSignIn.errorOrNull() as AppError.AuthorizationError).reason)

    // Sign in and deny Drive consent.
    fakeCredential.nextSignInResult =
      SignInCredentialResult.Success(
        buildIdToken(sub = "sub-1", email = "user@gmail.com", emailVerified = true, name = "User", nonce = "fixed-nonce"),
      )
    assertTrue(gateway.requestSignIn().isSuccess)

    fakeDriveAuth.nextResult = DriveScopeAuthResult.Denied("Consent denied")
    val denied = gateway.requestDriveAppDataScope()
    assertEquals(AuthFailureReason.DRIVE_SCOPE_MISSING, (denied.errorOrNull() as AppError.AuthorizationError).reason)
    assertEquals(DriveScopeStatus.MISSING, gateway.getCurrentSession().getOrNull()?.driveScopeStatus)

    // Grant Drive consent, then simulate server-side revocation (401 on verifyAccountMatch).
    fakeDriveAuth.nextResult =
      DriveScopeAuthResult.Granted("ya29.valid-initially", setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE))
    fakeDriveAbout.nextResult =
      DriveAboutLookupResult.Success(DriveAboutUser("user@gmail.com", "User", "perm-1"))
    assertTrue(gateway.requestDriveAppDataScope().getOrNull()!!.isReadyForDriveIo)

    fakeDriveAbout.nextResult = DriveAboutLookupResult.UnauthorizedOrRevoked(401, "Token revoked")
    val revokedCheck = gateway.verifyAccountMatch()
    assertEquals(AuthFailureReason.SESSION_EXPIRED, (revokedCheck.errorOrNull() as AppError.AuthorizationError).reason)
    assertEquals(DriveScopeStatus.REVOKED_OR_EXPIRED, gateway.getCurrentSession().getOrNull()?.driveScopeStatus)
    assertTrue(gateway.requireAuthorizedAccessToken().isFailure)

    // Re-grant and then signOut() success: everything cleared + clearCredentialState called.
    fakeDriveAbout.nextResult =
      DriveAboutLookupResult.Success(DriveAboutUser("user@gmail.com", "User", "perm-1"))
    assertTrue(gateway.requestDriveAppDataScope().getOrNull()!!.isReadyForDriveIo)

    assertTrue(gateway.signOut().isSuccess)
    assertEquals(1, fakeCredential.clearSessionCount)
    assertTrue(logs.contains("signout_completed"))
    val afterSignOut = gateway.getCurrentSession().getOrNull()!!
    assertNull(afterSignOut.signedInAccount)
    assertEquals(DriveScopeStatus.MISSING, afterSignOut.driveScopeStatus)
    assertEquals(AccountMatchStatus.NOT_SIGNED_IN, afterSignOut.accountMatchStatus)
    assertFalse(afterSignOut.isReadyForDriveIo)
    assertTrue(gateway.isSessionCacheWriteBlocked())
    assertTrue(gateway.requireAuthorizedAccessToken().isFailure)

    // FIND-AUTH-001: If credential clearing fails, signOut() MUST still wipe local sensitive state
    // AND return AppResult.Failure instead of falsely reporting success.
    assertTrue(gateway.requestSignIn().isSuccess)
    assertTrue(gateway.requestDriveAppDataScope().getOrNull()!!.isReadyForDriveIo)
    fakeCredential.nextClearSessionResult = Result.failure(IllegalStateException("ClearCredentialState failed with raw-secret-should-not-leak"))

    val failedSignOut = gateway.signOut()
    assertTrue(failedSignOut.isFailure)
    val err = failedSignOut.errorOrNull() as AppError.UnexpectedError
    assertEquals("CREDENTIAL_CLEAR_FAILED", err.code)
    assertFalse(err.message.contains("raw-secret-should-not-leak"))
    assertTrue(logs.contains("signout_credential_clear_failed"))
    assertFalse(logs.joinToString("\n").contains("raw-secret-should-not-leak"))

    // Local session MUST still be completely wiped despite provider failure.
    val sessionAfterFailedClear = gateway.getCurrentSession().getOrNull()!!
    assertNull(sessionAfterFailedClear.signedInAccount)
    assertEquals(DriveScopeStatus.MISSING, sessionAfterFailedClear.driveScopeStatus)
    assertEquals(AccountMatchStatus.NOT_SIGNED_IN, sessionAfterFailedClear.accountMatchStatus)
    assertFalse(sessionAfterFailedClear.isReadyForDriveIo)
    assertTrue(gateway.isSessionCacheWriteBlocked())
    assertTrue(gateway.requireAuthorizedAccessToken().isFailure)
  }

  @Test
  fun androidCredentialManagerAndAuthorizationResultHelpersEnforceGoogleIdAndStrictDriveScope() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cmAdapter =
      AndroidCredentialManagerAdapter(
        appContext = context,
        activityHost =
          object : AuthActivityHost {
            override fun requireActivityContext(): Context = context
            override suspend fun launchDriveResolution(pendingIntent: android.app.PendingIntent) =
              DriveResolutionResult(isOk = false, isCanceled = true, data = null)
          },
      )
    val unexpectedCred =
      cmAdapter.extractGoogleIdToken(
        GetCredentialResponse(CustomCredential("com.example.UNEXPECTED", Bundle())),
      )
    assertTrue(unexpectedCred is SignInCredentialResult.Failure)

    val driveAdapter =
      PlayServicesDriveAuthorizationAdapter(
        activityHost =
          object : AuthActivityHost {
            override fun requireActivityContext(): Context = context
            override suspend fun launchDriveResolution(pendingIntent: android.app.PendingIntent) =
              DriveResolutionResult(isOk = false, isCanceled = true, data = null)
          },
      )

    val missingDriveScope =
      AuthorizationResult(
        null,
        "token-without-appdata",
        null,
        listOf("https://www.googleapis.com/auth/drive.file"),
        null,
        null,
      )
    assertTrue(driveAdapter.evaluateAuthorizationResult(missingDriveScope) is DriveScopeAuthResult.Missing)

    val grantedAppData =
      AuthorizationResult(
        null,
        "token-with-appdata",
        null,
        listOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE),
        null,
        null,
      )
    val grantedEval = driveAdapter.evaluateAuthorizationResult(grantedAppData)
    assertTrue(grantedEval is DriveScopeAuthResult.Granted)
    assertEquals("token-with-appdata", (grantedEval as DriveScopeAuthResult.Granted).accessToken)
  }

  @Test
  fun infrastructureUsesNoLegacyGoogleSignInAndRespectsLayerBoundaries() {
    var root: File? = File(".").canonicalFile
    while (root != null && !File(root, "settings.gradle.kts").exists()) {
      root = root.parentFile
    }
    val projectRoot = requireNotNull(root)

    val infraSources = File(projectRoot, "infrastructure/src/main").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    assertTrue(infraSources.isNotEmpty())
    for (file in infraSources) {
      val content = file.readText()
      assertFalse(
        "Deprecated GoogleSignIn API found in ${file.path}",
        content.contains("com.google.android.gms.auth.api.signin"),
      )
      assertFalse(
        "Broad Drive scope found in ${file.path}",
        content.contains("auth/drive.file") || content.contains("auth/drive\""),
      )
      assertFalse(
        "android.util.Log must not be called in ${file.path}",
        content.contains("android.util.Log"),
      )
    }

    val gatewayContract: AuthGateway =
      createGateway(FakeCredentialManagerAdapter(), FakeDriveAuthorizationAdapter(), FakeDriveAboutApiClient())
    assertTrue(gatewayContract is DriveAccessTokenProvider)
  }

  private fun createGateway(
    credentialAdapter: CredentialManagerAdapter,
    driveAuthAdapter: DriveAuthorizationAdapter,
    driveAboutApiClient: DriveAboutApiClient,
    logs: MutableList<String>? = null,
    jwksHealthy: AtomicBoolean = AtomicBoolean(true),
  ): GoogleAuthGateway {
    val jwksClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient { req ->
        if (jwksHealthy.get()) {
          TestGoogleRsaKeyFixtures.jsonResponse(
            request = req,
            code = 200,
            body = TestGoogleRsaKeyFixtures.jwksJson(primaryKey.publicJwk()),
            headers = mapOf("Cache-Control" to "public, max-age=3600"),
          )
        } else {
          TestGoogleRsaKeyFixtures.jsonResponse(
            request = req,
            code = 503,
            body = """{"error":"unavailable"}""",
          )
        }
      }
    val validator =
      GoogleIdTokenValidator(
        jwksProvider = OkHttpGoogleJwksProvider(okHttpClient = jwksClient, nowEpochMillis = { nowSeconds * 1000L }),
        nowEpochSeconds = { nowSeconds },
      )
    return GoogleAuthGateway(
      config = GoogleAuthConfig(serverClientId = testClientId),
      credentialManagerAdapter = credentialAdapter,
      driveAuthorizationAdapter = driveAuthAdapter,
      driveAboutApiClient = driveAboutApiClient,
      idTokenValidator = validator,
      nonceGenerator = { "fixed-nonce" },
      logger = AuthDiagnosticLogger { event -> logs?.add(event) },
    )
  }

  private fun buildIdToken(
    sub: String,
    email: String?,
    emailVerified: Boolean,
    name: String?,
    nonce: String,
  ): String =
    TestGoogleRsaKeyFixtures.signRs256Jwt(
      signingKey = primaryKey,
      claims =
        TestGoogleRsaKeyFixtures.googleClaims(
          nowSeconds = nowSeconds,
          subject = sub,
          audience = testClientId,
          nonce = nonce,
          email = email,
          emailVerified = emailVerified,
          name = name,
        ),
    )

  private class FakeCredentialManagerAdapter : CredentialManagerAdapter {
    var nextSignInResult: SignInCredentialResult = SignInCredentialResult.NoCredential("Unset")
    var nextClearSessionResult: Result<Unit> = Result.success(Unit)
    var clearSessionCount: Int = 0

    override suspend fun signIn(
      serverClientId: String,
      nonce: String,
      filterByAuthorizedAccountsFirst: Boolean,
    ): SignInCredentialResult = nextSignInResult

    override suspend fun clearSession(): Result<Unit> {
      clearSessionCount += 1
      return nextClearSessionResult
    }
  }

  private class FakeDriveAuthorizationAdapter : DriveAuthorizationAdapter {
    var nextResult: DriveScopeAuthResult = DriveScopeAuthResult.Missing("Unset")
    var callCount: Int = 0
    var lastAccountHint: String? = null

    override suspend fun requestDriveAppDataAuthorization(accountEmailHint: String?): DriveScopeAuthResult {
      callCount += 1
      lastAccountHint = accountEmailHint
      return nextResult
    }
  }

  private class FakeDriveAboutApiClient : DriveAboutApiClient {
    var nextResult: DriveAboutLookupResult = DriveAboutLookupResult.Failure("Unset")

    override suspend fun fetchAboutUser(accessToken: String): DriveAboutLookupResult = nextResult
  }
}
