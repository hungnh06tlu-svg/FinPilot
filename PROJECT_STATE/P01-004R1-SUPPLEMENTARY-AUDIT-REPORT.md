# P01-004R1 SUPPLEMENTARY SECURITY & SYNC AUDIT REPORT — FinPilot

**Audit ID:** `P01-004R1`  
**Mode:** `STRICT GOVERNANCE / READ-ONLY / NO SOURCE MODIFICATION`  
**Canonical Repository:** `https://github.com/hungnh06tlu-svg/FinPilot` (`main`)  
**Audited GitHub/main HEAD:** `381eb0c1aacf38c96abf57ad7a2bc2bd52638901` (`2026-12-16T05:26:46Z`)  
**Pre-P01-004 Baseline Commit:** `3fcec5b1d316f539cdb5c30050a98087a9de2028` (`2026-12-16T04:17:09Z`, parent `f0acb3e72fa1b272a4f49b52c270a6147c1531b5`)  
**Audit Date:** 2026-12-16  
**Post-Audit Project State (Pending Owner Review):** `P01-004` = `AUDIT UNDER REVIEW` | `P01-005` = `NOT STARTED / LOCKED`

---

## A. Executive Summary

- **Verified GitHub/main Baseline:** Live `GitHub/main` HEAD is `381eb0c1aacf38c96abf57ad7a2bc2bd52638901` (direct child of `3fcec5b1d316f539cdb5c30050a98087a9de2028`), containing `26` changed/added paths representing `P01-004` implementation, tests, dependencies, governance updates, and `P01-004` deliverables. All `153/153` tracked GitHub blobs match the local AI Studio workspace `100%` (`0` missing, `0` mismatched).
- **Overall Conclusion:** **`FAIL — SECURITY FINDINGS`**.
- **Confirmed Security Vulnerability:** **YES — 1 CRITICAL (`FIND-SEC-001`) and 1 HIGH (`FIND-SEC-002`) security finding confirmed**, plus **1 MEDIUM claims-validation finding (`FIND-SEC-003`)**, **1 MEDIUM GitHub sync documentation discrepancy (`FIND-SYNC-001`)**, and **low/architectural observations (`FIND-SYNC-002`, `FIND-ARCH-001`, `FIND-SCOPE-001`, `FIND-AUTH-001`)**:
  - `GoogleIdTokenValidator.kt` decodes the Base64URL JWT header and payload and checks claim fields (`iss`, `sub`, `aud`, `exp`, `nonce`), **but performs ZERO cryptographic signature verification** (no `RS256` verification, no `kid` header lookup, no Google JWKS public key fetch/cache/rotation, and no fail-closed signature check). Forged JWTs with arbitrary signature bytes are accepted as valid credentials, and `email_verified` is trusted from an unverified JWT payload.
  - Because this is a strict **READ-ONLY AUDIT**, zero source files, build scripts, manifests, or existing `/PROJECT_STATE/` documents were modified.

---

## B. Repository & Sync Audit

### 1. Live `GitHub/main` HEAD & Commit Chain
- **HEAD:** `381eb0c1aacf38c96abf57ad7a2bc2bd52638901` (`2026-12-16T05:26:46Z`)
  - **Parent:** `3fcec5b1d316f539cdb5c30050a98087a9de2028` (`P01-003` final sync reconciliation)
  - **Commit Message:** `feat(deps): add Google Play Services Auth dependencies` (`Add play-services-auth and kotlinx-coroutines-play-services to support Google Identity Services and Drive OAuth integration.`)
- **Pre-`P01-004` Baseline:** `3fcec5b1d316f539cdb5c30050a98087a9de2028` (`2026-12-16T04:17:09Z`, parent `f0acb3e72fa1b272a4f49b52c270a6147c1531b5`).
- **Workspace Parity Check:** Verified `153/153` tracked blobs on `381eb0c` against local workspace files by Git blob SHA-1 (`MISSING=[]`, `MISMATCHED=[]`). Workspace also contains local `debug.keystore`, `debug.keystore.base64`, and build caches/outputs outside Git tracking.

### 2. Changed Paths & Patch Verification
- GitHub commit `381eb0c` has **`26` changed paths**: `4` modified build/application/test files, `12` added `:infrastructure` files, `6` modified `/PROJECT_STATE/` governance docs, and `4` added `P01-004` deliverables (`P01-004-EXECUTION-REPORT.md`, `P01-004-CHANGED-FILES.md`, `P01-004.patch`, `P01-004-SHA256-MANIFEST.txt`).
- `PROJECT_STATE/P01-004-CHANGED-FILES.md` lists all `26` paths accurately.
- `git diff --binary 3fcec5b..381eb0c` (excluding `PROJECT_STATE/P01-004.patch` and `PROJECT_STATE/P01-004-SHA256-MANIFEST.txt`) matches `PROJECT_STATE/P01-004.patch` **byte-for-byte** (`135,859` bytes), and `git apply --check` on a clean checkout of `3fcec5b` **PASSES**.

### 3. SHA-256 Manifest Verification
- Recalculated SHA-256 digests directly from raw bytes fetched from `GitHub/main` (`381eb0c`) for all **`25`** entries in `PROJECT_STATE/P01-004-SHA256-MANIFEST.txt` (`24` modified/added paths + `PROJECT_STATE/P01-004.patch`).
- **Result:** **`25/25 VERIFIED`** (`0` mismatches, `0` failures). `PROJECT_STATE/P01-004-SHA256-MANIFEST.txt` itself is not listed inside itself (standard self-referential manifest exclusion).

### 4. Documentation Consistency vs Live GitHub (`FIND-SYNC-001`, `FIND-SYNC-002`)
- **Contradiction Confirmed (`FIND-SYNC-001`, MEDIUM):** `P01-004` is already committed and pushed on `GitHub/main` (`381eb0c`), yet `MASTER_STATE.md` (lines 5, 15, 47, 60), `CURRENT_TASK.md` (lines 6, 25), `TASK_REGISTRY.md` (lines 5, 42), `EVIDENCE_INDEX.md` (line 213), `DETAILED_PLAN.md` (line 41), `CHANGELOG.md` (line 9), and `P01-004-EXECUTION-REPORT.md` (line 81) inside `381eb0c` still label `P01-004` as `PATCH GENERATED — SYNC PENDING` beyond `3fcec5b`.
- **Commit Message Scope Mismatch (`FIND-SYNC-002`, LOW):** Commit `381eb0c` is titled `feat(deps): add Google Play Services Auth dependencies`, which describes only the dependency change rather than the 26-file `P01-004` auth implementation, `:application` model change, tests, and governance artifacts.

---

## C. Google ID Token Security Audit (Highest Priority)

Audited files:
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidator.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGateway.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AndroidCredentialManagerAdapter.kt`
- `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidatorTest.kt`
- `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGatewayAndMatchGuardTest.kt`

### 1. Cryptographic Signature Verification — **FAIL (`FIND-SEC-001`, CRITICAL)**
1. **No Signature Verification:** `GoogleIdTokenValidator.validate()` (`GoogleIdTokenValidator.kt:36–95`) splits `rawIdToken` into 3 segments (`segments[0..2]`), checks that `segments.size == 3` and none are blank (`lines 41–44`), decodes `segments[0]` and `segments[1]` via `Base64.decode`, and **never reads, decodes, or cryptographically verifies `segments[2]` (the JWS signature)**.
2. **No `RS256` Enforcement or `kid` Lookup:** Lines 46–49 check only `!alg.isBlank() && !alg.equals("none", ignoreCase = true)`. Any algorithm string such as `"HS256"` passes, and header `"kid"` is never inspected or matched against Google's JWK set (`https://www.googleapis.com/oauth2/v3/certs`).
3. **No Public Key Management / Fail-Closed Verification:** There is zero JWKS HTTP client, zero public key parsing/caching, zero `Cache-Control`/`max-age` key rotation handling, and zero fail-closed behavior when Google public keys cannot be retrieved or verified.
4. **JWT Decoding != Token Verification:** Relying solely on Base64URL decoding + claim inspection is **not** ID token authentication. As documented in the code's own KDoc (`GoogleIdTokenValidator.kt:26–30`), signature verification was omitted in code; in a zero-backend app (`ADR-006`) where no server verifies the ID token, omitting on-device RS256 JWKS verification constitutes a **CRITICAL confirmed vulnerability** if any untrusted/injected token source or adapter reaches `GoogleAuthGateway`.
5. **Premature Trust of `email_verified`:** `GoogleAuthGateway.kt:64–86` calls `idTokenValidator.validate(...)` and immediately copies `validated.emailVerified` and `validated.email` into `VolatileSessionState` and subsequently passes `signedInEmailVerified` to `AccountMatchGuard.evaluate(...)`. Because the JWT signature was never cryptographically verified, `email_verified = true` and `sub` in a forged JWT are trusted without proof of Google issuance.

### 2. Claims Validation Review
- **`iss`:** Checked against `{"https://accounts.google.com", "accounts.google.com"}` (`lines 53–56, 129`).
- **`sub`:** Checked non-blank (`lines 58–61`).
- **`aud`:** Checked non-blank and equal to `expectedAudience` when non-blank (`lines 63–69`). Note: if `expectedAudience` is null/blank, `GoogleIdTokenValidator` skips audience comparison (mitigated in `GoogleAuthGateway.kt:45–53` which rejects blank `serverClientId`).
- **`exp`:** Checked `exp + clockSkewSeconds > nowEpochSeconds` (`lines 71–80`, default `clockSkewSeconds = 60L`).
- **`nonce`:** Checked equal to `expectedNonce` when `expectedNonce != null` (`lines 82–85`).
- **`iat` / `nbf` / `alg` pinning (`FIND-SEC-003`, MEDIUM):** `iat` and `nbf` are not validated, and `alg` is not pinned to `"RS256"`. Also `GoogleAuthConfig.driveAboutEndpointUrl` (`GoogleAuthConfig.kt:15,20`) accepts any non-blank string without requiring `https://` scheme.

### 3. Security Test Coverage Review (`FIND-SEC-002`, HIGH)
- **What IS tested (`GoogleIdTokenValidatorTest.kt`):** Valid claims extraction, blank/2-part malformed JWT, `alg = "none"`, expired `exp`, wrong `aud`, wrong `nonce`, and `email_verified = false`.
- **What is NOT tested / Proven Broken:**
  - Zero tests for RS256 signature verification, tampered payload with real signature, wrong/missing `kid`, key rotation, or JWKS network failure fail-closed behavior.
  - `GoogleIdTokenValidatorTest.buildFakeJwt()` (`lines 122–132`) sets `signature: String = "sig-bytes"`, proving empirically that invalid/garbage signature bytes are accepted rather than rejected.

---

## D. Account Matching Audit

Audited files: `AccountMatchGuard.kt`, `GoogleAuthGateway.kt`, `PlayServicesDriveAuthorizationAdapter.kt`, `OkHttpDriveAboutApiClient.kt`, `AndroidCredentialManagerAdapter.kt`, `PortModels.kt`, `AuthGateway.kt`.

1. **Separated Flows (`PASS`):**
   - Step A (`AndroidCredentialManagerAdapter`) uses `CredentialManager` (`GetGoogleIdOption` / `GetSignInWithGoogleOption`) requesting only Google ID tokens with zero Drive OAuth scopes and zero deprecated `GoogleSignIn` APIs.
   - Step B (`PlayServicesDriveAuthorizationAdapter`) uses `Identity.getAuthorizationClient(...)` requesting strictly `Scope("https://www.googleapis.com/auth/drive.appdata")` only (and verifies `grantedScopes` if non-empty and checks non-blank `accessToken` without calling `toGoogleSignInAccount()`).
   - `GoogleAuthGateway.requestDriveAppDataScope()` blocks Step B (`AuthFailureReason.NOT_SIGNED_IN`) if no user is signed in (`lines 150–160`).
2. **Account Identity & Non-Conflation of `sub` and `permissionId` (`PASS` on guard logic; conditional on `FIND-SEC-001`):**
   - `AccountMatchGuard.evaluate()` (`AccountMatchGuard.kt:33–95`) never compares OpenID `sub` (`signedInAccount.accountId`) to Drive `permissionId` (`driveAboutUser.permissionId`). It normalizes and compares `signedInAccount.email` (requiring `signedInEmailVerified == true`) against `driveAboutUser.emailAddress` fetched from `OkHttpDriveAboutApiClient` (`GET .../drive/v3/about?fields=user(emailAddress,displayName,permissionId,me)`).
   - *Condition from Section C:* Because `signedInAccount.email` and `signedInEmailVerified` originate from `GoogleIdTokenValidator` (`FIND-SEC-001`), account-match soundness inherits the ID-token signature gap until RS256 verification is added.
3. **Fail-Closed & Drive I/O / Cache Write Gating (`PASS`):**
   - `AccountMatchGuard` blocks Drive I/O (`isDriveIoAllowed = false`) and blocks session cache writes (`blockSessionCacheWrites = true`) for `NOT_SIGNED_IN`, `DRIVE_SCOPE_MISSING`, `UNVERIFIED` (`email_verified == false`, missing email, or `about.get` failure), and `MISMATCH`.
   - `GoogleAuthGateway.requireAuthorizedAccessToken()` (`lines 367–424`) is the `DriveAccessTokenProvider` gate and refuses tokens unless `driveScopeStatus == GRANTED`, `accountMatchStatus == MATCHED`, `snapshot.isReadyForDriveIo == true`, and `driveAccessToken` is non-blank. On `MISMATCH`, `REVOKED_OR_EXPIRED` (`401`/`403`), account switch during `requestSignIn()`, or `signOut()`, the in-memory `driveAccessToken` is explicitly wiped (`null`).
4. **Token Handling & Logging (`PASS`):**
   - Tokens reside solely in volatile `VolatileSessionState` protected by `Mutex`; zero disk/Room/DataStore/SharedPreferences persistence and zero `android.util.Log` calls in `infrastructure/src/main`.
   - Minor note (`FIND-AUTH-001`, LOW): `GoogleAuthGateway.signOut()` (`lines 354–364`) clears all local volatile state reliably even if `credentialManagerAdapter.clearSession()` fails, but returns `AppResult.Success(Unit)` on `clearSession()` failure without surfacing a warning/error.
   - Compatibility note (`INFO`): `PortModels.kt:296–310` keeps `idMatched || emailMatched` in `AuthSessionSnapshot.isReadyForDriveIo` for backward compatibility with `P01-003` unit tests; in `GoogleAuthGateway`, `driveAccountId` holds `permissionId` (never `sub`) and `AccountMatchGuard` enforces email matching strictly.

---

## E. Architecture & Scope Audit

1. **4-Layer Module & Dependency Boundaries (`PASS`):**
   - Direct Gradle dependency inspection (`./gradlew ...dependencies`) confirms:
     - `:domain` (`compileClasspath`): `kotlin-stdlib:2.4.21` only (zero Android/Google/OkHttp).
     - `:application` (`compileClasspath`): `project :domain` + `kotlin-stdlib:2.4.21` only.
     - `:app` (`debugCompileClasspath`): `project :application` only (zero `:domain` or `:infrastructure` dependency).
   - `ArchitectureBoundaryTest` (`4/4 PASS`), `DomainLayerBoundaryTest` (`1/1 PASS`), `ApplicationLayerBoundaryTest` (`1/1 PASS`), `InfrastructureLayerBoundaryTest` (`1/1 PASS`), and `RepositoryPortsAndIsolationTest` (`5/5 PASS`) confirm zero layer violations and zero Firebase/Gemini/Secrets plugins.
2. **Scope Compliance (`PASS`):**
   - Grep and file inspection across `381eb0c` confirm zero out-of-scope implementations: no Drive file CRUD / `AppDataFolder` repo (`P01-005`), no write queue / retry / conflict engine (`P01-006`), no `Room`/`DataStore`, no `P02` financial models/transactions, no UI screens (`P04`), no Firebase/Firestore/Cloud SQL/Gemini, and zero edits to `metadata.json`, `.env.example`, `debug.keystore*`, `signingConfigs`, `FINANCIAL_RULES.md`, or frozen ADRs.
   - `PortModels.kt` modification (`driveAccountEmail: String? = null`) was strictly minimal and documented in `P01-004-EXECUTION-REPORT.md` §3.
3. **Composition-Root Status (`FIND-ARCH-001`, INFO — Owner Decision Pending):**
   - `:app` does not depend on `:infrastructure` (`app/build.gradle.kts:70–71`), and `ArchitectureBoundaryTest` / `RepositoryPortsAndIsolationTest` prohibit `:app/src/main` from importing `.infrastructure.*` or `.application.port.*`. Consequently, `GoogleAuthGateway` and `AuthActivityHost` are implemented in `:infrastructure` but are **not yet wired into `MainActivity` or a composition root**. Selecting a composition-root pattern (e.g., a dedicated `:di`/`:composition` module or an approved ADR allowing `:app` root wiring only) remains an architectural decision for the project owner.

---

## F. Test & Build Evidence

### 1. Independently Re-Executed Build & Test Run (Current Audit Session)
- Command: `JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser" ./gradlew :domain:test :application:test :infrastructure:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon --rerun-tasks --console=plain`
- Outcome: **`BUILD SUCCESSFUL in 1m 45s` (`83 actionable tasks: 83 executed`)**.
- Observed JUnit XML Results (**`41/41 PASS`, `0` failures, `0` errors, `0` skipped**):
  - `:domain:test` (`9/9`): `DomainLayerBoundaryTest` (`1`), `SpaceIsolationGuardTest` (`3`), `DomainBaseTypesTest` (`5`).
  - `:application:test` (`13/13`): `ApplicationLayerBoundaryTest` (`1`), `ApplicationContractsTest` (`7`), `RepositoryPortsAndIsolationTest` (`5`).
  - `:infrastructure:testDebugUnitTest` (`13/13`): `InfrastructureLayerBoundaryTest` (`1`), `GoogleIdTokenValidatorTest` (`3`), `OkHttpDriveAboutApiClientTest` (`1` against localhost JDK `HttpServer`), `GoogleAuthGatewayAndMatchGuardTest` (`8` against fake adapters + Robolectric `CustomCredential`/`AuthorizationResult` helpers).
  - `:app:testDebugUnitTest` (`6/6`): `ArchitectureBoundaryTest` (`4`), `ExampleRobolectricTest` (`1`), `ExampleUnitTest` (`1`).

### 2. Evidence Distinction & Verification Gaps
- **Verified by Direct Execution:** All `41` unit/boundary/Robolectric tests exist in source and ran to `PASS` in this audit session; `:app:assembleDebug` built cleanly.
- **Reported / Verified Indirectly:** `compile_applet` was reported PASS in `P01-004-EXECUTION-REPORT.md` (not re-invoked during this read-only audit since `assembleDebug` and all unit tests already ran cleanly).
- **NOT VERIFIED (No Live Integration / External Runtime):**
  - `AndroidCredentialManagerAdapter.signIn()` (`CredentialManager.getCredential`) and `clearSession()` (`clearCredentialState`) against real Google Play Services on a device/emulator (blocked by missing external Google Cloud OAuth Client IDs and headless container without Play Services UI).
  - `PlayServicesDriveAuthorizationAdapter.requestDriveAppDataAuthorization()` (`AuthorizationClient.authorize` + `PendingIntent` `ActivityResult` resolution) against live Play Services.
  - `OkHttpDriveAboutApiClient` against live `https://www.googleapis.com/drive/v3/about` over TLS.
- **Missing Tests (`FIND-SEC-002`):** Cryptographic ID token signature verification tests (forged signature rejection, `kid` lookup/mismatch, JWKS key rotation, JWKS network fail-closed, `iat`/`nbf` bounds).

---

## G. Findings Register

| ID | Category | Severity | Location | Evidence Summary | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `FIND-SEC-001` | Confirmed Vulnerability | **CRITICAL** | `GoogleIdTokenValidator.kt:36–95`, `GoogleAuthGateway.kt:55–86` | ID token JWT is Base64URL-decoded and claims checked, with **zero RS256 cryptographic signature verification**, no `kid`/JWKS check, and `email_verified` trusted from unverified JWT payload. | **OPEN** |
| `FIND-SEC-002` | Missing Security Tests | **HIGH** | `GoogleIdTokenValidatorTest.kt:122–132`, `GoogleAuthGatewayAndMatchGuardTest.kt` | No tests reject invalid/forged signatures, wrong/missing `kid`, key rotation, or JWKS failure; `buildFakeJwt` uses `"sig-bytes"` and passes. | **OPEN** |
| `FIND-SEC-003` | Validation Gap | **MEDIUM** | `GoogleIdTokenValidator.kt:46–85`, `GoogleAuthConfig.kt:15,20` | `alg` not pinned to `RS256` (only rejects blank/`none`); `iat`/`nbf` not checked; `driveAboutEndpointUrl` does not enforce `https://`. | **OPEN** |
| `FIND-SYNC-001` | GitHub Sync Doc Drift | **MEDIUM** | `MASTER_STATE.md`, `CURRENT_TASK.md`, `TASK_REGISTRY.md`, `EVIDENCE_INDEX.md`, `DETAILED_PLAN.md`, `CHANGELOG.md`, `P01-004-EXECUTION-REPORT.md` | Commit `381eb0c` is already pushed on `GitHub/main`, yet committed docs still read `PATCH GENERATED — SYNC PENDING` beyond `3fcec5b`. | **OPEN** |
| `FIND-SYNC-002` | Sync Metadata | **LOW** | GitHub commit `381eb0c` | Commit message `feat(deps): add Google Play Services Auth dependencies` only reflects dependency changes, not full 26-file `P01-004` delivery. | **OPEN** |
| `FIND-AUTH-001` | Error Propagation | **LOW** | `GoogleAuthGateway.kt:354–364` | `signOut()` wipes volatile state safely but swallows `credentialManagerAdapter.clearSession()` failures and returns `AppResult.Success(Unit)`. | **OPEN** |
| `FIND-ARCH-001` | Architecture Decision Needed | **INFO** | `app/build.gradle.kts`, `ArchitectureBoundaryTest.kt`, `AuthClientPorts.kt` | Composition-root wiring between `:app` and `:infrastructure` (`AuthActivityHost` / `GoogleAuthGateway`) awaits owner/ADR decision (`ADR-013`–`ADR-015`). | **DEFERRED (Owner Decision)** |
| `FIND-EXT-001` | External Runtime Unverified | **INFO** | `GoogleAuthConfig.kt`, Play Services adapters | Live `CredentialManager`, `AuthorizationClient`, and `drive.googleapis.com/drive/v3/about` E2E flows are unverified pending external Google Cloud OAuth setup and Play Services runtime. | **PENDING EXTERNAL CONFIG** |

---

## H. Final Assessment

**`FAIL — SECURITY FINDINGS`**

`P01-004` correctly implements separated Sign-In vs `drive.appdata` OAuth flow structure, strict `drive.appdata` scoping, `sub != permissionId` separation, fail-closed `AccountMatchGuard` Drive/cache gating, volatile memory token handling, 4-layer dependency isolation, and reproducible patch/SHA-256 artifacts (`25/25 VERIFIED`, `41/41` unit/Robolectric tests passing). However, **omitting cryptographic signature verification in `GoogleIdTokenValidator` (`FIND-SEC-001`, CRITICAL)**—where JWT decoding is treated as validation and `email_verified` is trusted without RS256/JWKS signature verification—and the corresponding **absence of cryptographic rejection tests (`FIND-SEC-002`, HIGH)** preclude passing `P01-004` until remediated and re-audited.

---

## I. Recommended Next Action

Do **NOT** unlock `P01-005`. Request explicit owner authorization for a narrow **`P01-004R2` Security Remediation & Post-Sync Reconciliation** task covering:
1. Implementing real cryptographic `RS256` Google ID token signature verification in `GoogleIdTokenValidator` using Google JWKS (`https://www.googleapis.com/oauth2/v3/certs`), `kid` lookup, key rotation/HTTP cache handling, `alg == "RS256"` pinning, `iat`/`nbf` checks, HTTPS endpoint validation, and **fail-closed** rejection when public keys cannot be fetched or verified (never trusting `email_verified` before signature verification).
2. Adding security unit tests with real RSA test keys verifying valid RS256 tokens, forged/tampered signatures, unknown/missing `kid`, key rotation, `HS256`/algorithm confusion rejection, and JWKS fetch failure fail-closed behavior.
3. Reconciling `PROJECT_STATE/` sync wording (`381eb0c` already on `GitHub/main`) after `P01-004R2` verification, and recording an owner decision on composition-root DI wiring (`FIND-ARCH-001`) and external Google Cloud OAuth setup (`FIND-EXT-001`).
