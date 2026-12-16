# P01-004 CHANGED FILES — FinPilot

**Task:** `P01-004 — Google Identity Services & Separate Drive OAuth`  
**Verified Baseline Commit:** `3fcec5b1d316f539cdb5c30050a98087a9de2028` *(parent `f0acb3e72fa1b272a4f49b52c270a6147c1531b5`)*  
**Execution Date:** 2026-12-16  

---

## 1. Modified Build, Application & Test Files (`4`)
1. `gradle/libs.versions.toml` — Added `playServicesAuth = "21.1.1"` and `kotlinxCoroutinesPlayServices = "1.10.2"` (`play-services-auth`, `kotlinx-coroutines-play-services`) alongside pre-existing `androidx-credentials`, `googleid`, and `okhttp`.
2. `infrastructure/build.gradle.kts` — Enabled `testOptions.unitTests.isIncludeAndroidResources = true` and declared `:infrastructure` dependencies (`androidx.credentials`, `androidx.credentials.play.services`, `googleid`, `play.services.auth`, `kotlinx.coroutines.*`, `okhttp`, and Robolectric/JUnit test dependencies).
3. `application/src/main/kotlin/com/hungnh06tlu/finpilot/application/port/PortModels.kt` — Backward-compatibly extended `AuthSessionSnapshot` with `driveAccountEmail: String? = null` and updated `isReadyForDriveIo` to verify email equality alongside `accountId` equality without conflating OpenID `sub` and Drive `permissionId`.
4. `application/src/test/kotlin/com/hungnh06tlu/finpilot/application/port/RepositoryPortsAndIsolationTest.kt` — Added assertions verifying `AuthSessionSnapshot.isReadyForDriveIo` when `driveAccountId` is a Drive `permissionId` and `driveAccountEmail` matches vs mismatches.

---

## 2. Created `:infrastructure` Source, Manifest & Test Files (`12`)
1. `infrastructure/src/main/AndroidManifest.xml` — Declared normal install-time `android.permission.INTERNET` for Drive `about.get` identity verification.
2. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthConfig.kt` — Canonical OAuth constants (`DRIVE_APPDATA_SCOPE`, `DRIVE_ABOUT_USER_URL`) and `GoogleAuthConfig` (no hardcoded OAuth client IDs).
3. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidator.kt` — On-device Google ID token JWT structure/claims validator extracting `sub`, `email`, `email_verified`, `name`, `aud`, `iss`, `exp`, and `nonce` without logging raw tokens.
4. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AuthClientPorts.kt` — Infrastructure UI-host bridge (`AuthActivityHost`, `DriveResolutionResult`), adapter ports (`CredentialManagerAdapter`, `DriveAuthorizationAdapter`, `DriveAboutApiClient`), redacted diagnostic logger interface (`AuthDiagnosticLogger`), and Drive I/O token gate (`DriveAccessTokenProvider`).
5. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AndroidCredentialManagerAdapter.kt` — Android Credential Manager + `googleid` Sign-In implementation (`GetGoogleIdOption`, `GetSignInWithGoogleOption`, `clearCredentialState`; zero Drive scopes, zero legacy `GoogleSignIn` APIs).
6. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/PlayServicesDriveAuthorizationAdapter.kt` — Separate `AuthorizationClient` consent flow requesting strictly `https://www.googleapis.com/auth/drive.appdata` only.
7. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClient.kt` — OkHttp Drive v3 `about.get` (`fields=user(emailAddress,displayName,permissionId,me)`) client mapping `200`, `401`/`403`, and transient errors without logging tokens.
8. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AccountMatchGuard.kt` — Deterministic guard (`ADR-004`, `DRIVE_SYNC_RULES.md` §1) comparing verified Sign-In email against Drive `about.get` email (never comparing `sub` to `permissionId`; blocking Drive I/O and session cache writes on `NOT_SIGNED_IN`, `DRIVE_SCOPE_MISSING`, `UNVERIFIED`, or `MISMATCH`).
9. `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGateway.kt` — `AuthGateway` + `DriveAccessTokenProvider` implementation managing volatile memory-only session/token lifecycle under a `Mutex`.
10. `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidatorTest.kt` — Robolectric tests for JWT validation, rejection of malformed/`alg=none`/expired/wrong-audience/wrong-nonce tokens, unverified email handling, and zero token leakage.
11. `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClientTest.kt` — Robolectric + local `HttpServer` test verifying real OkHttp `about.get` requests, JSON parsing, and `401`/`503` handling.
12. `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGatewayAndMatchGuardTest.kt` — Robolectric unit/integration suite covering Sign-In success/cancel/failure, separate `drive.appdata` grant/denial/revocation, account match/mismatch/unverified/re-auth recovery, `sub != permissionId` separation, blocked Drive I/O & cache writes, sign-out cleanup, zero token leakage, and boundary/no-legacy-GSI checks.

---

## 3. Modified Governance Documents (`6`, inside `/PROJECT_STATE/`)
*(Note: prior to `P01-004` edits, the `6` governance files updated in `3fcec5b` were synchronized from live `GitHub/main` so the workspace matched `3fcec5b` 100%.)*
1. `PROJECT_STATE/MASTER_STATE.md`
2. `PROJECT_STATE/CURRENT_TASK.md`
3. `PROJECT_STATE/TASK_REGISTRY.md`
4. `PROJECT_STATE/EVIDENCE_INDEX.md`
5. `PROJECT_STATE/DETAILED_PLAN.md`
6. `PROJECT_STATE/CHANGELOG.md`

---

## 4. Created Governance Deliverables (`4`, inside `/PROJECT_STATE/`)
1. `PROJECT_STATE/P01-004-EXECUTION-REPORT.md` *(included in `P01-004.patch`)*
2. `PROJECT_STATE/P01-004-CHANGED-FILES.md` *(included in `P01-004.patch`)*
3. `PROJECT_STATE/P01-004.patch` *(Git patch against `3fcec5b1d316f539cdb5c30050a98087a9de2028`)*
4. `PROJECT_STATE/P01-004-SHA256-MANIFEST.txt` *(SHA-256 verification manifest)*

---

## 5. Explicitly Unchanged Files
- Zero changes to `:domain/**`, `:app/**`, `metadata.json`, `.env.example`, `debug.keystore`, `debug.keystore.base64`, `FINANCIAL_RULES.md`, `ARCHITECTURE_DECISION_LOG.md`, `AuthGateway.kt`, `FinPilotApplicationApi.kt`, or any historical `P00`/`P01-001*`/`P01-002*`/`P01-003*` artifact.
