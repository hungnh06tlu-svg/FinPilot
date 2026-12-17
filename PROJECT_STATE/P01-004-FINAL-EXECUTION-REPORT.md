# P01-004 FINALIZATION — EXECUTION REPORT
## Architecture Decision (`ADR-019`), Composition Root & Integration Verification

**Task ID:** `P01-004 FINALIZATION` *(completing architecture & wiring finalization for `P01-004`)*  
**Task Title:** `Owner-Authorized Architecture Decision, Composition Root & Integration Verification`  
**Phase:** `P01 — Project and Storage Foundation`  
**Canonical Repository:** `https://github.com/hungnh06tlu-svg/FinPilot` (`main`)  
**Verified Starting Baseline:** `8501c16e25125b19438bf70581ed8f78ab8d2114` (`2026-12-17T00:57:30Z`, parent `254e9fbac8a8dfdc4eeaf17f942c183a4cdadbd9`)  
**`P01-004` Status:** **`IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`**  
**Workspace Export Status:** **`PATCH GENERATED — SYNC PENDING`** beyond `8501c16e25125b19438bf70581ed8f78ab8d2114`  
**Next Tasks (`P01-005`–`P01-007`):** **`NOT STARTED / LOCKED`**  
**Report Date:** 2026-12-17  

---

## 1. Baseline Audit & Parity Verification

1. **GitHub/main HEAD Verification:** Live `GitHub/main` HEAD was verified at `8501c16e25125b19438bf70581ed8f78ab8d2114` (`docs(state): finalize P01-004R2 reconciliation report`, parent `254e9fbac8a8dfdc4eeaf17f942c183a4cdadbd9`).
2. **Pre-Edit File Parity:** All `163/163` tracked files from the canonical `8501c16e` tarball were restored and verified byte-for-byte before edits (`0` missing, `0` unexpected diffs).
3. **Pre-Existing Credential Check:** Confirmed `google_oauth_web_client_id`, hardcoded OAuth Client IDs, and OAuth secrets were absent (`0` pre-existing secrets; `metadata.json` matches Option B `FinPilot`).

---

## 2. Recorded Architecture Decision (`ADR-019`)

Recorded in `PROJECT_STATE/ARCHITECTURE_DECISION_LOG.md` (with `ADR-001`–`ADR-018` preserved untouched):

- **Decision:** `:app` **MAY** depend on `:infrastructure` **exclusively at the application composition root** (`com.hungnh06tlu.finpilot.composition`) using explicit dependency construction/injection to instantiate Infrastructure implementations and connect them to Application ports (`AuthGateway`).
- **Isolation Preservation:**
  - Presentation/UI (`SessionReadinessScreen`, UI composables, and non-composition `:app` code) consumes Application contracts (`SessionSyncContract`) exclusively and NEVER imports `:domain`, `:infrastructure`, `:application.port`, Drive clients, or OAuth tokens.
  - Global mutable service locators and hidden dependency containers are strictly prohibited.
  - `:domain` remains pure JVM Kotlin (`kotlin-stdlib` only); `:application` depends only on `:domain` (`kotlin-stdlib` only); `:infrastructure` implements `:application` ports (`AuthGateway`) without modifying `P01-004R2` security protections.

---

## 3. Composition Root & Application Wiring Delivered

1. **Application Contract & Service (`:application`):**
   - `FinPilotApplicationApi.kt`: Added `requestGoogleSignIn()`, `requestDriveAppDataAuthorization()`, and `signOutSession()` returning `AppResult<ConnectionStatusDto>` on `SessionSyncContract`.
   - `SessionAuthApplicationService.kt`: Explicit constructor injection of `AuthGateway`; maps `AuthSessionSnapshot` -> `ConnectionStatusDto` (`SyncHealthStatus`: `IDLE`, `DRIVE_PERMISSION_REQUIRED`, `ACCOUNT_MISMATCH`, `ERROR`), clears account label on `ACCOUNT_MISMATCH`, and preserves truthful `CREDENTIAL_CLEAR_FAILED` failure propagation on `signOut()`.
2. **Stateless Composition Root (`:app` `com.hungnh06tlu.finpilot.composition`):**
   - `ActivityAuthHost.kt`: Implements `AuthActivityHost` on `ComponentActivity`, registering `ActivityResultContracts.StartIntentSenderForResult()` during `onCreate`, guarding concurrent prompts with `Mutex` + `CompletableDeferred<DriveResolutionResult>`, and failing closed if the activity is finishing/destroyed.
   - `FinPilotCompositionRoot.kt`: Stateless `object` (`0` mutable fields) exposing `create(activity, serverClientId, logger): FinPilotAppGraph` where `FinPilotAppGraph` exposes ONLY `sessionSyncContract: SessionSyncContract`. Wires `ActivityAuthHost`, `GoogleAuthConfig`, `OkHttpGoogleJwksProvider`, `GoogleIdTokenValidator`, `AndroidCredentialManagerAdapter`, `PlayServicesDriveAuthorizationAdapter`, `OkHttpDriveAboutApiClient`, `GoogleAuthGateway` -> `SessionAuthApplicationService`.
   - `MainActivity.kt` & `SessionReadinessScreen.kt`: Instantiates `FinPilotCompositionRoot.create(this, getString(R.string.google_oauth_web_client_id))` in `onCreate` and renders a clean Material 3 session readiness view consuming `SessionSyncContract` exclusively (`R.string.google_oauth_web_client_id` kept empty `""`).

---

## 4. Security Guarantee Preservation (`P01-004R2` Intact)

- **RS256 & JWKS Verification Unchanged:** `GoogleIdTokenValidator` (`RS256` + `kid` pinning, `alg=none`/`HS256`/inline-key header rejection, claim checks post-signature) and `OkHttpGoogleJwksProvider` (`https://www.googleapis.com/oauth2/v3/certs`, no redirects, rate-limited rotation, fail-closed) remain byte-for-byte unchanged in `:infrastructure`.
- **`AccountMatchGuard` & Redirect Protection Unchanged:** `OkHttpDriveAboutApiClient` (`https://www.googleapis.com/drive/v3/about`, no redirects) and `GoogleAuthGateway` (`ACCOUNT_MISMATCH` blocks Drive access, truthful `CREDENTIAL_CLEAR_FAILED` on `signOut()`) remain byte-for-byte unchanged.
- **Fail-Closed Default Config:** Verified in `FinPilotCompositionRootTest` that tapping Sign-In with blank `R.string.google_oauth_web_client_id` returns `AppError.ValidationError` (`"Google OAuth Web Client ID is not configured."`) with zero fallback or mock bypass.
- **No Secrets or Client IDs Committed:** Confirmed zero OAuth Web Client IDs, client secrets, API keys, or tokens appear in any source file, resource file, build config, or report.

---

## 5. Verification Summary

- **`compile_applet`:** `Build succeeded - the applet is compiled`.
- **Full Gradle Test & Build Run:**
  `JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser" ./gradlew :domain:test :application:test :infrastructure:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon --rerun-tasks --console=plain` -> **`BUILD SUCCESSFUL`**, **`55/55` automated tests PASS** (`:domain:test` `9/9`, `:application:test` `16/16`, `:infrastructure:testDebugUnitTest` `20/20`, `:app:testDebugUnitTest` `10/10`).
- **Instrumentation Source Compilation:** `:app:compileDebugAndroidTestKotlin` -> `BUILD SUCCESSFUL` (`ExampleInstrumentedTest.kt` compiles; NOT executed in headless container).
- **Architecture Boundary Tests:** `ArchitectureBoundaryTest` (`4/4` PASS), `RepositoryPortsAndIsolationTest` (`5/5` PASS), `DomainLayerBoundaryTest` (`1/1` PASS), `ApplicationLayerBoundaryTest` (`1/1` PASS), `InfrastructureLayerBoundaryTest` (`1/1` PASS).
- **Patch & Manifest Verification:** `PROJECT_STATE/P01-004-FINAL.patch` applies cleanly to `8501c16e25125b19438bf70581ed8f78ab8d2114` (`git apply --check`), and `PROJECT_STATE/P01-004-FINAL-SHA256-MANIFEST.txt` passes `sha256sum -c`.

---

## 6. External Google Cloud OAuth Owner Checklist (`FIND-EXT-001`)

Live Play Services sign-in and Drive `AppDataFolder` consent require the following external steps performed by the project owner (without committing secrets or client secrets into Git):

1. **Select or Create Google Cloud Project:**
   - Open Google Cloud Console and select/create the project dedicated to **FinPilot**.
   - Enable **Google Drive API** (`drive.googleapis.com`).
2. **Configure Google Auth Platform / OAuth Consent Screen:**
   - Choose User Type (`External` for personal/testing use), set app name **FinPilot**, support email, and developer contact email.
   - Add restricted/minimal scope **`https://www.googleapis.com/auth/drive.appdata`** only (never request broader `drive` scopes).
   - While app status is `Testing`, add all Google accounts used for live device verification under **Test users**.
3. **Obtain Signing Certificate SHA-1 Fingerprint (Owner Keystore):**
   - Run locally on the owner's build machine against the actual Android debug/release keystore used to sign the APK:
     ```bash
     ./gradlew :app:signingReport
     # or for a specific keystore:
     keytool -list -v -keystore <path-to-your-keystore> -alias <your-key-alias>
     ```
   - *Container Ephemeral Keystore Note:* The AI Studio container generates an ephemeral `debug.keystore` only for container builds (its SHA-1 is container-local and does **not** remain tracked in GitHub); always register the SHA-1 from the owner's actual Android Studio / CI / upload keystore(s).
4. **Create Android OAuth 2.0 Client ID (in Google Cloud Console):**
   - Application type: **Android**
   - Package name: **`com.hungnh06tlu.finpilot`** *(must match `applicationId` in `app/build.gradle.kts`)*
   - SHA-1 certificate fingerprint: paste the SHA-1 from Step 3 (register separate Android OAuth clients if signing debug vs release/Play App Signing with distinct keystores).
5. **Create Web Application OAuth 2.0 Client ID (Required by Credential Manager ID Token `serverClientId`):**
   - Application type: **Web application** (no Android client secret should be copied into Android).
   - Copy the generated Web Application **Client ID** (`<id>.apps.googleusercontent.com`) — **never** embed any Web Client Secret in the Android app.
6. **Bind Web Client ID & Verify on Physical Device / Play Services Emulator:**
   - Set `<string name="google_oauth_web_client_id" translatable="false">YOUR_WEB_CLIENT_ID</string>` in `app/src/main/res/values/strings.xml` (or inject via build config/resource override without committing secrets).
   - Install debug APK on a Google Play Services device/emulator, run:
     1. **Sign in with Google** -> verify `CredentialManager` picker + RS256 ID token + JWKS fetch succeed.
     2. **Authorize Drive AppData** (same Google account) -> verify `drive.appdata` consent + `about.get` match pass.
     3. **Mismatch Guard Test** (authorize Drive under a different Google account) -> verify `Account mismatch — Drive I/O blocked`.
     4. **Sign Out** -> verify local session reset and clean re-prompt.

---

## 7. Status & Scope Lock Confirmation

- **`P01-004` Status:** **`IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`** (`FIND-ARCH-001` resolved in composition root; `FIND-EXT-001` awaiting external Google Cloud OAuth setup + live device verification; `PATCH GENERATED — SYNC PENDING` beyond `8501c16e25125b19438bf70581ed8f78ab8d2114`).
- **`P01-005`, `P01-006`, and `P01-007` Status:** Strictly **`NOT STARTED / LOCKED`**. No `AppDataFolder` manifest/space JSON CRUD, write queue, retry, backup/restore, Room, DataStore, Firebase, or Gemini features were implemented.
