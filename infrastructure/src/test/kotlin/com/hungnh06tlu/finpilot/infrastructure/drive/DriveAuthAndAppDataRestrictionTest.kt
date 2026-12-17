package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthSessionSnapshot
import com.hungnh06tlu.finpilot.application.port.AuthenticatedAccount
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import com.hungnh06tlu.finpilot.infrastructure.auth.CredentialManagerAdapter
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAboutApiClient
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAboutLookupResult
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAboutUser
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAuthorizationAdapter
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveScopeAuthResult
import com.hungnh06tlu.finpilot.infrastructure.auth.FinPilotOAuthConstants
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthConfig
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthGateway
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleIdTokenValidator
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleJwksProvider
import com.hungnh06tlu.finpilot.infrastructure.auth.JwksKeyResolution
import com.hungnh06tlu.finpilot.infrastructure.auth.SignInCredentialResult
import com.hungnh06tlu.finpilot.infrastructure.auth.TestGoogleRsaKeyFixtures
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DriveAuthAndAppDataRestrictionTest {

  private val rsaKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-drive-auth-1")
  private val nowSeconds = 1_765_900_000L

  @Test
  fun signedOutMissingScopeMismatchAndUnknownMatchNeverIssueAnyDriveRequest() = runTest {
    val authStub = FakeAuthSessionAndTokenProvider()
    val fakeDrive = InMemoryFakeDriveAppDataClient()
    val manifestRepo = DriveManifestRepository(authStub, authStub, fakeDrive)
    val spaceRepo = DriveSpaceRepository(authStub, authStub, fakeDrive)
    val spaceId = SpaceId("space_personal")

    // 1. Signed out
    authStub.snapshot =
      AuthSessionSnapshot(
        signedInAccount = null,
        driveScopeStatus = DriveScopeStatus.MISSING,
        driveAccountId = null,
        accountMatchStatus = AccountMatchStatus.NOT_SIGNED_IN,
      )
    val outErr = manifestRepo.loadGlobalManifest().errorOrNull() as AppError.AuthorizationError
    assertEquals(AuthFailureReason.NOT_SIGNED_IN, outErr.reason)
    assertTrue(spaceRepo.loadSpace(spaceId).errorOrNull() is AppError.AuthorizationError)

    // 2. Missing scope
    authStub.snapshot =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-1", "owner@gmail.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.MISSING,
        driveAccountId = null,
        accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
      )
    val missingScopeErr = spaceRepo.exists(spaceId).errorOrNull() as AppError.AuthorizationError
    assertEquals(AuthFailureReason.DRIVE_SCOPE_MISSING, missingScopeErr.reason)

    // 3. Revoked / expired scope
    authStub.snapshot =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-1", "owner@gmail.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.REVOKED_OR_EXPIRED,
        driveAccountId = null,
        accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
      )
    val expiredErr = manifestRepo.loadGlobalManifest().errorOrNull() as AppError.AuthorizationError
    assertEquals(AuthFailureReason.SESSION_EXPIRED, expiredErr.reason)

    // 4. Account mismatch
    authStub.snapshot =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-1", "owner@gmail.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.GRANTED,
        driveAccountId = "perm-2",
        accountMatchStatus = AccountMatchStatus.MISMATCH,
        driveAccountEmail = "other@gmail.com",
      )
    val mismatchErr = spaceRepo.fetchRemoteMetadata(spaceId).errorOrNull() as AppError.AuthorizationError
    assertEquals(AuthFailureReason.ACCOUNT_MISMATCH, mismatchErr.reason)

    // 5. Unknown / unverified status
    authStub.snapshot =
      AuthSessionSnapshot(
        signedInAccount = AuthenticatedAccount("sub-1", "owner@gmail.com", "Owner"),
        driveScopeStatus = DriveScopeStatus.GRANTED,
        driveAccountId = "perm-1",
        accountMatchStatus = AccountMatchStatus.UNVERIFIED,
        driveAccountEmail = "owner@gmail.com",
      )
    val unverifiedErr = manifestRepo.loadGlobalManifest().errorOrNull() as AppError.AuthorizationError
    assertEquals(AuthFailureReason.ACCOUNT_MISMATCH, unverifiedErr.reason)

    assertEquals("Zero Drive client calls may execute before MATCHED auth", 0, fakeDrive.totalCalls)
  }

  @Test
  fun realGoogleAuthGatewayMatchedSessionEnablesDriveIoWhileMismatchBlocksItAndLogsNoTokens() = runTest {
    val logs = mutableListOf<String>()
    val secretDriveToken = "ya29.real-gateway-secret-token"
    val clientId = "web-client.apps.googleusercontent.com"
    val idToken =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        signingKey = rsaKey,
        claims =
          TestGoogleRsaKeyFixtures.googleClaims(
            nowSeconds = nowSeconds,
            issuer = "https://accounts.google.com",
            subject = "google-sub-777",
            audience = clientId,
            email = "owner@gmail.com",
            emailVerified = true,
            name = "Owner",
            nonce = "nonce-123",
            issuedAtSeconds = nowSeconds - 30,
            expiresAtSeconds = nowSeconds + 3600,
          ),
      )

    var driveEmail = "different@gmail.com"
    val gateway =
      GoogleAuthGateway(
        config = GoogleAuthConfig(serverClientId = clientId),
        credentialManagerAdapter =
          object : CredentialManagerAdapter {
            override suspend fun signIn(
              serverClientId: String,
              nonce: String,
              filterByAuthorizedAccountsFirst: Boolean,
            ): SignInCredentialResult = SignInCredentialResult.Success(idToken = idToken, displayNameHint = "Owner")

            override suspend fun clearSession(): Result<Unit> = Result.success(Unit)
          },
        driveAuthorizationAdapter =
          object : DriveAuthorizationAdapter {
            override suspend fun requestDriveAppDataAuthorization(accountEmailHint: String?): DriveScopeAuthResult =
              DriveScopeAuthResult.Granted(
                accessToken = secretDriveToken,
                grantedScopes = setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE),
              )
          },
        driveAboutApiClient =
          object : DriveAboutApiClient {
            override suspend fun fetchAboutUser(accessToken: String): DriveAboutLookupResult =
              DriveAboutLookupResult.Success(
                DriveAboutUser(emailAddress = driveEmail, displayName = "Drive User", permissionId = "perm-777"),
              )
          },
        idTokenValidator =
          GoogleIdTokenValidator(
            jwksProvider =
              object : GoogleJwksProvider {
                override suspend fun resolvePublicRsaKey(kid: String): JwksKeyResolution =
                  JwksKeyResolution.Found(rsaKey.publicJwk())
              },
            nowEpochSeconds = { nowSeconds },
          ),
        nonceGenerator = { "nonce-123" },
        logger = { logs.add(it) },
      )

    val observedAuthHeaders = mutableListOf<String>()
    val mockHttp =
      FakeDriveTestFixtures.mockOkHttpClient { req ->
        req.header("Authorization")?.let { observedAuthHeaders.add(it) }
        FakeDriveTestFixtures.jsonResponse(req, 200, """{"files":[]}""")
      }
    val httpDriveClient = OkHttpDriveAppDataClient(okHttpClient = mockHttp, logger = { logs.add(it) })
    val manifestRepo = DriveManifestRepository(gateway, httpDriveClient)
    val spaceRepo = DriveSpaceRepository(gateway, httpDriveClient)

    // Sign in + mismatch Drive account -> Drive I/O blocked
    assertTrue(gateway.requestSignIn().isSuccess)
    assertTrue(gateway.requestDriveAppDataScope().isSuccess)
    assertEquals(AccountMatchStatus.MISMATCH, gateway.getCurrentSession().getOrNull()?.accountMatchStatus)
    assertEquals(AuthFailureReason.ACCOUNT_MISMATCH, (manifestRepo.loadGlobalManifest().errorOrNull() as AppError.AuthorizationError).reason)
    assertEquals(AuthFailureReason.ACCOUNT_MISMATCH, (spaceRepo.exists(SpaceId("sp1")).errorOrNull() as AppError.AuthorizationError).reason)
    assertEquals(0, observedAuthHeaders.size)

    // Switch Drive response to matching email & re-authorize -> Drive I/O authorized
    driveEmail = "OWNER@gmail.com"
    assertTrue(gateway.requestDriveAppDataScope().isSuccess)
    assertEquals(AccountMatchStatus.MATCHED, gateway.getCurrentSession().getOrNull()?.accountMatchStatus)

    val loadEmpty = manifestRepo.loadGlobalManifest()
    assertTrue(loadEmpty.isSuccess)
    assertEquals(1, observedAuthHeaders.size)
    assertEquals("Bearer $secretDriveToken", observedAuthHeaders[0])
    assertFalse(gateway.isSessionCacheWriteBlocked())

    // Ensure token never leaked into diagnostic logs
    assertTrue(logs.none { it.contains(secretDriveToken) || it.contains(idToken) || it.contains("Bearer") })
  }
}
