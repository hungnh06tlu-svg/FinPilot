package com.hungnh06tlu.finpilot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.hungnh06tlu.finpilot.presentation.SessionReadinessScreen
import com.hungnh06tlu.finpilot.presentation.ui.theme.FinPilotTheme
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import java.util.Date
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionReadinessUiIntegrationTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun uiTransitionsThroughSignInMismatchVerificationMatchedAndSignOutViaCompositionGraph() {
    val rsaKey: RSAKey =
      RSAKeyGenerator(2048)
        .keyID("finpilot-ui-kid-1")
        .keyUse(KeyUse.SIGNATURE)
        .algorithm(JWSAlgorithm.RS256)
        .generate()

    var driveAboutEmail = "wrong.account@example.com"

    val graph =
      FinPilotCompositionRoot.assembleSessionGraph(
        config = GoogleAuthConfig(serverClientId = "ui-test-client.apps.googleusercontent.com"),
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
                  .subject("sub-ui-1")
                  .audience(serverClientId)
                  .issueTime(Date((nowSec - 5L) * 1000L))
                  .expirationTime(Date((nowSec + 600L) * 1000L))
                  .claim("nonce", nonce)
                  .claim("email", "owner@example.com")
                  .claim("email_verified", true)
                  .claim("name", "FinPilot Owner")
                  .build()
              val jwt =
                SignedJWT(
                  JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.keyID).build(),
                  claims,
                ).apply { sign(RSASSASigner(rsaKey.toPrivateKey())) }
              return SignInCredentialResult.Success(jwt.serialize(), "FinPilot Owner")
            }

            override suspend fun clearSession(): Result<Unit> = Result.success(Unit)
          },
        driveAuthorizationAdapter =
          object : DriveAuthorizationAdapter {
            override suspend fun requestDriveAppDataAuthorization(
              accountEmailHint: String?,
            ): DriveScopeAuthResult =
              DriveScopeAuthResult.Granted(
                accessToken = "ya29.ui-test-token",
                grantedScopes = setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE),
              )
          },
        driveAboutApiClient =
          object : DriveAboutApiClient {
            override suspend fun fetchAboutUser(accessToken: String): DriveAboutLookupResult =
              DriveAboutLookupResult.Success(
                DriveAboutUser(
                  emailAddress = driveAboutEmail,
                  displayName = "Drive User",
                  permissionId = "perm-ui-1",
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

    composeTestRule.setContent {
      FinPilotTheme {
        SessionReadinessScreen(
          appName = "FinPilot",
          sessionSyncContract = graph.sessionSyncContract,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Not signed in").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("session_sign_in_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Signed in as owner@example.com").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Permission required").performScrollTo().assertIsDisplayed()

    // Mismatch wipes volatile Drive token, blocks verification, and surfaces mismatch banner.
    composeTestRule.onNodeWithTag("session_drive_auth_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("session_feedback_banner").performScrollTo().assertIsDisplayed()

    // Re-authorizing with a matching Drive account unlocks verified status, and Verify re-confirms it.
    driveAboutEmail = "owner@example.com"
    composeTestRule.onNodeWithTag("session_drive_auth_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Verified matching account").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("session_verify_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Verified matching account").performScrollTo().assertIsDisplayed()

    // Sign out clears session cleanly.
    composeTestRule.onNodeWithTag("session_sign_out_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Not signed in").performScrollTo().assertIsDisplayed()
  }
}
