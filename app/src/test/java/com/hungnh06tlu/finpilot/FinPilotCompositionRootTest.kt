package com.hungnh06tlu.finpilot

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.SessionSyncContract
import com.hungnh06tlu.finpilot.application.contract.SyncHealthStatus
import com.hungnh06tlu.finpilot.composition.FinPilotAppGraph
import com.hungnh06tlu.finpilot.composition.FinPilotCompositionRoot
import com.hungnh06tlu.finpilot.infrastructure.auth.CredentialManagerAdapter
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAboutApiClient
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAboutLookupResult
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAboutUser
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAuthorizationAdapter
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveScopeAuthResult
import com.hungnh06tlu.finpilot.infrastructure.auth.FinPilotOAuthConstants
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthConfig
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleIdTokenValidator
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleJwksProvider
import com.hungnh06tlu.finpilot.infrastructure.auth.JwksKeyResolution
import com.hungnh06tlu.finpilot.infrastructure.auth.SignInCredentialResult
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import java.lang.reflect.Modifier
import java.util.Date
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinPilotCompositionRootTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun mainActivityBootsCompositionRootAndFailsClosedWhenOAuthClientIdUnconfigured() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("finpilot_foundation_title").assertIsDisplayed()
    composeTestRule.onNodeWithTag("session_status_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Not signed in").assertIsDisplayed()

    composeTestRule.onNodeWithTag("session_sign_in_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("session_feedback_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Google OAuth Web Client ID is not configured.").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun compositionRootConnectsPortsToInfraAndEnforcesAccountMatchThroughPresentationApi() = runTest {
    val rsaKey: RSAKey =
      RSAKeyGenerator(2048)
        .keyID("finpilot-test-kid-1")
        .keyUse(KeyUse.SIGNATURE)
        .algorithm(JWSAlgorithm.RS256)
        .generate()

    var currentEmailForDriveAbout = "other@example.com"
    var clearedSessionCount = 0

    val graph =
      FinPilotCompositionRoot.assembleSessionGraph(
        config = GoogleAuthConfig(serverClientId = "test-web-client-id.apps.googleusercontent.com"),
        credentialManagerAdapter =
          object : CredentialManagerAdapter {
            override suspend fun signIn(
              serverClientId: String,
              nonce: String,
              filterByAuthorizedAccountsFirst: Boolean,
            ): SignInCredentialResult {
              val nowSec = System.currentTimeMillis() / 1000L
              val claims =
                JWTClaimsSet.Builder()
                  .issuer("https://accounts.google.com")
                  .subject("google-sub-001")
                  .audience(serverClientId)
                  .issueTime(Date((nowSec - 5L) * 1000L))
                  .expirationTime(Date((nowSec + 600L) * 1000L))
                  .claim("nonce", nonce)
                  .claim("email", "owner@example.com")
                  .claim("email_verified", true)
                  .claim("name", "FinPilot Owner")
                  .build()
              val signedJwt =
                SignedJWT(
                  JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.keyID).build(),
                  claims,
                ).apply { sign(RSASSASigner(rsaKey.toPrivateKey())) }
              return SignInCredentialResult.Success(
                idToken = signedJwt.serialize(),
                displayNameHint = "FinPilot Owner",
              )
            }

            override suspend fun clearSession(): Result<Unit> {
              clearedSessionCount += 1
              return Result.success(Unit)
            }
          },
        driveAuthorizationAdapter =
          object : DriveAuthorizationAdapter {
            override suspend fun requestDriveAppDataAuthorization(
              accountEmailHint: String?,
            ): DriveScopeAuthResult =
              DriveScopeAuthResult.Granted(
                accessToken = "ya29.ephemeral-test-access-token",
                grantedScopes = setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE),
              )
          },
        driveAboutApiClient =
          object : DriveAboutApiClient {
            override suspend fun fetchAboutUser(accessToken: String): DriveAboutLookupResult =
              DriveAboutLookupResult.Success(
                DriveAboutUser(
                  emailAddress = currentEmailForDriveAbout,
                  displayName = "Drive User",
                  permissionId = "perm-999",
                  isMe = true,
                ),
              )
          },
        idTokenValidator =
          GoogleIdTokenValidator(
            jwksProvider =
              object : GoogleJwksProvider {
                override suspend fun resolvePublicRsaKey(kid: String): JwksKeyResolution =
                  if (kid == rsaKey.keyID) {
                    JwksKeyResolution.Found(rsaKey.toPublicJWK())
                  } else {
                    JwksKeyResolution.Failed("Unknown kid")
                  }
              },
          ),
      )

    val contract: SessionSyncContract = graph.sessionSyncContract

    val signedIn = contract.requestGoogleSignIn().getOrNull()!!
    assertTrue(signedIn.isSignedIn)
    assertFalse(signedIn.isDriveScopeGranted)
    assertFalse(signedIn.isAccountMatchVerified)
    assertEquals("owner@example.com", signedIn.accountDisplayLabel)
    assertEquals(SyncHealthStatus.DRIVE_PERMISSION_REQUIRED, signedIn.syncStatus)

    // Mismatched Drive account must fail AccountMatchGuard and block verified Drive readiness.
    val mismatchStatus = contract.requestDriveAppDataAuthorization().getOrNull()!!
    assertTrue(mismatchStatus.isSignedIn)
    assertTrue(mismatchStatus.isDriveScopeGranted)
    assertFalse(mismatchStatus.isAccountMatchVerified)
    assertEquals(SyncHealthStatus.ACCOUNT_MISMATCH, mismatchStatus.syncStatus)

    // Matching Drive account unlocks verified session state cleanly.
    currentEmailForDriveAbout = "OWNER@example.com"
    val matchedStatus = contract.requestDriveAppDataAuthorization().getOrNull()!!
    assertTrue(matchedStatus.isSignedIn)
    assertTrue(matchedStatus.isDriveScopeGranted)
    assertTrue(matchedStatus.isAccountMatchVerified)
    assertEquals(SyncHealthStatus.IDLE, matchedStatus.syncStatus)

    val signedOut = contract.signOutSession().getOrNull()!!
    assertFalse(signedOut.isSignedIn)
    assertFalse(signedOut.isAccountMatchVerified)
    assertEquals(1, clearedSessionCount)
  }

  @Test
  fun compositionRootCreatesIsolatedGraphsWithoutGlobalMutableStateOrExposedInfraTypes() {
    val activityA = Robolectric.buildActivity(ComponentActivity::class.java).create().get()
    val activityB = Robolectric.buildActivity(ComponentActivity::class.java).create().get()

    val graphA = FinPilotCompositionRoot.create(activityA, "")
    val graphB = FinPilotCompositionRoot.create(activityB, "")

    assertNotSame(graphA, graphB)
    assertNotSame(graphA.sessionSyncContract, graphB.sessionSyncContract)

    // FinPilotCompositionRoot must contain zero mutable static fields (no global service locator).
    val mutableStaticFields =
      FinPilotCompositionRoot::class.java.declaredFields.filter { field ->
        field.name != "INSTANCE" && !Modifier.isFinal(field.modifiers)
      }
    assertTrue(
      "Composition root must not hold mutable global state: $mutableStaticFields",
      mutableStaticFields.isEmpty(),
    )

    // FinPilotAppGraph must expose ONLY Presentation-facing Application contracts.
    for (field in FinPilotAppGraph::class.java.declaredFields) {
      val typeName = field.type.name
      assertFalse("Graph must not expose infrastructure type $typeName", typeName.contains(".infrastructure."))
      assertFalse("Graph must not expose port type $typeName", typeName.contains(".application.port."))
      assertFalse("Graph must not expose domain type $typeName", typeName.contains(".domain."))
    }

    // Calling real wired graph with empty OAuth config fails cleanly via ValidationError.
    kotlinx.coroutines.runBlocking {
      val signInResult = graphA.sessionSyncContract.requestGoogleSignIn()
      assertTrue(signInResult.isFailure)
      val err = signInResult.errorOrNull() as AppError.ValidationError
      assertEquals("serverClientId", err.field)
    }
  }
}
