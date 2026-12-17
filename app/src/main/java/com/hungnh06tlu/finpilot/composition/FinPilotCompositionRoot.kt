package com.hungnh06tlu.finpilot.composition

import androidx.activity.ComponentActivity
import com.hungnh06tlu.finpilot.application.contract.SessionSyncContract
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.service.SessionAuthApplicationService
import com.hungnh06tlu.finpilot.infrastructure.auth.AndroidCredentialManagerAdapter
import com.hungnh06tlu.finpilot.infrastructure.auth.AuthDiagnosticLogger
import com.hungnh06tlu.finpilot.infrastructure.auth.CredentialManagerAdapter
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAboutApiClient
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAuthorizationAdapter
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthConfig
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthGateway
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleIdTokenValidator
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleJwksProvider
import com.hungnh06tlu.finpilot.infrastructure.auth.NoOpAuthDiagnosticLogger
import com.hungnh06tlu.finpilot.infrastructure.auth.OkHttpDriveAboutApiClient
import com.hungnh06tlu.finpilot.infrastructure.auth.OkHttpGoogleJwksProvider
import com.hungnh06tlu.finpilot.infrastructure.auth.PlayServicesDriveAuthorizationAdapter

/**
 * Presentation-facing dependency graph exposing Application contracts exclusively (`ADR-014`, `ADR-019`).
 * Never exposes Infrastructure adapters, Drive clients, or OAuth tokens to Presentation/UI.
 */
data class FinPilotAppGraph(
  val sessionSyncContract: SessionSyncContract,
)

/**
 * Stateless application composition root (`ADR-019`) constructing and connecting Infrastructure
 * implementations to Application ports without global mutable state or a service locator.
 */
object FinPilotCompositionRoot {

  fun create(
    activity: ComponentActivity,
    serverClientId: String,
    logger: AuthDiagnosticLogger = NoOpAuthDiagnosticLogger,
  ): FinPilotAppGraph {
    val activityHost = ActivityAuthHost(activity)
    val config = GoogleAuthConfig(serverClientId = serverClientId)
    val jwksProvider: GoogleJwksProvider = OkHttpGoogleJwksProvider()
    val idTokenValidator = GoogleIdTokenValidator(jwksProvider = jwksProvider)
    val credentialManagerAdapter: CredentialManagerAdapter =
      AndroidCredentialManagerAdapter(
        appContext = activity.applicationContext,
        activityHost = activityHost,
      )
    val driveAuthorizationAdapter: DriveAuthorizationAdapter =
      PlayServicesDriveAuthorizationAdapter(activityHost = activityHost)
    val driveAboutApiClient: DriveAboutApiClient = OkHttpDriveAboutApiClient()

    return assembleSessionGraph(
      config = config,
      credentialManagerAdapter = credentialManagerAdapter,
      driveAuthorizationAdapter = driveAuthorizationAdapter,
      driveAboutApiClient = driveAboutApiClient,
      idTokenValidator = idTokenValidator,
      logger = logger,
    )
  }

  internal fun assembleSessionGraph(
    config: GoogleAuthConfig,
    credentialManagerAdapter: CredentialManagerAdapter,
    driveAuthorizationAdapter: DriveAuthorizationAdapter,
    driveAboutApiClient: DriveAboutApiClient,
    idTokenValidator: GoogleIdTokenValidator,
    logger: AuthDiagnosticLogger = NoOpAuthDiagnosticLogger,
  ): FinPilotAppGraph {
    val authGateway: AuthGateway =
      GoogleAuthGateway(
        config = config,
        credentialManagerAdapter = credentialManagerAdapter,
        driveAuthorizationAdapter = driveAuthorizationAdapter,
        driveAboutApiClient = driveAboutApiClient,
        idTokenValidator = idTokenValidator,
        logger = logger,
      )
    val sessionSyncContract: SessionSyncContract =
      SessionAuthApplicationService(authGateway = authGateway)
    return FinPilotAppGraph(sessionSyncContract = sessionSyncContract)
  }
}
