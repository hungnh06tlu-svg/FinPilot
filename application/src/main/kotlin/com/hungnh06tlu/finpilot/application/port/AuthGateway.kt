package com.hungnh06tlu.finpilot.application.port

import com.hungnh06tlu.finpilot.application.contract.AppResult

/**
 * Port for Google Sign-In session identity and separate Drive `drive.appdata` authorization
 * (`ADR-004`, `DRIVE_SYNC_RULES.md` §1).
 *
 * Semantic exception:
 * - Authentication and Drive OAuth scope verification are account/session-global operations,
 *   not owned by any single Space. Therefore [AuthGateway] intentionally takes no `SpaceId`
 *   parameter and enforces account-matching globally before any Drive I/O.
 */
interface AuthGateway {

  suspend fun getCurrentSession(): AppResult<AuthSessionSnapshot>

  suspend fun verifyAccountMatch(): AppResult<AuthSessionSnapshot>

  suspend fun requestSignIn(): AppResult<AuthSessionSnapshot>

  suspend fun requestDriveAppDataScope(): AppResult<AuthSessionSnapshot>

  suspend fun signOut(): AppResult<Unit>
}
