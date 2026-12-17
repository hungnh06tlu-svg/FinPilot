# P01-004R2 — CHANGED FILES INVENTORY

**Task ID:** `P01-004R2` *(remediating `P01-004`)*  
**Task Title:** `Google ID Token Security Remediation`  
**Canonical Repository:** `https://github.com/hungnh06tlu-svg/FinPilot` (`main`)  
**Verified Base Commit:** `161885e9af029f6294e3ecebc64f47a2c3beac44` (`2026-12-16T06:48:07Z`, parent `381eb0c1aacf38c96abf57ad7a2bc2bd52638901`)  
**Export Status:** `PATCH GENERATED — SYNC PENDING` beyond `161885e9af029f6294e3ecebc64f47a2c3beac44`  
**Last Updated:** 2026-12-16  

---

## 1. Summary Counts (vs Verified `GitHub/main` Baseline `161885e9af029f6294e3ecebc64f47a2c3beac44`)

| Category | Modified | Added | Deleted | Total |
| :--- | :---: | :---: | :---: | :---: |
| Build & Dependency Configuration (`gradle/`, `:infrastructure`) | 2 | 0 | 0 | **2** |
| Main Application Source (`:infrastructure` only) | 4 | 1 | 0 | **5** |
| Unit & Security Tests (`:infrastructure` only) | 3 | 1 | 0 | **4** |
| Governance State Documents (`/PROJECT_STATE/`) | 6 | 0 | 0 | **6** |
| `P01-004R2` Deliverables (`/PROJECT_STATE/`, inside patch except `.patch` & manifest) | 0 | 5 | 0 | **5** |
| **Total Workspace Deltas** | **15** | **7** | **0** | **22** |

*Patch Packaging Note:* `PROJECT_STATE/P01-004R2.patch` captures all **20** code, build, test, governance, and report deliverables relative to `161885e9af029f6294e3ecebc64f47a2c3beac44` (excluding `P01-004R2.patch` itself and `P01-004R2-SHA256-MANIFEST.txt` to avoid self-referential hashing loops).

---

## 2. Build & Dependency Configuration Changes (`2` Files)

| Path | Action | Scope / Rationale |
| :--- | :---: | :--- |
| `gradle/libs.versions.toml` | Modified | Added `nimbusJoseJwt = "10.11.1"` and `nimbus-jose-jwt = { group = "com.nimbusds", name = "nimbus-jose-jwt", version.ref = "nimbusJoseJwt" }`. |
| `infrastructure/build.gradle.kts` | Modified | Added `implementation(libs.nimbus.jose.jwt)` strictly inside `:infrastructure` (`compileClasspath` of `:domain`, `:application`, and `:app` untouched). |

---

## 3. Main Source Code Changes (`5` Files — Strictly `:infrastructure`)

| Path | Action | Summary of Change |
| :--- | :---: | :--- |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthConfig.kt` | Modified | Added `GOOGLE_JWKS_URL`, `GOOGLE_API_HOST`, `DRIVE_ABOUT_PATH`, `GOOGLE_JWKS_PATH`, `MAX_CLOCK_SKEW_SECONDS = 300L`, `validateDriveAboutEndpointUrl()`, `validateGoogleJwksEndpointUrl()`, and constructor validation on `jwksEndpointUrl`, `driveAboutEndpointUrl`, and `clockSkewSeconds` (`FIND-SEC-003`). |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClient.kt` | Modified | Enforced `FinPilotOAuthConstants.validateDriveAboutEndpointUrl(endpointUrl)`, bounded OkHttp timeouts (`1..15s` connect/read, `1..30s` call), disabled HTTP/SSL redirects (`followRedirects(false)`, `followSslRedirects(false)`), and rejected `3xx` redirects (`FIND-SEC-003`). |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleJwksProvider.kt` | Added | Added `JwksKeyResolution`, `GoogleJwksProvider`, and `OkHttpGoogleJwksProvider` pinned to `https://www.googleapis.com/oauth2/v3/certs` with disabled redirects, bounded timeouts, single-flight coalescing (`Mutex` + `CompletableDeferred`), HTTP caching (`Cache-Control`, `Expires`/`Date`, `Age`, `ETag`/`Last-Modified`/`304`), unknown-`kid` rotation with rate limit & negative-`kid` cache, duplicate/ambiguous `kid` rejection, RSA key suitability validation (`>= 2048`-bit, `use=sig`, `alg=RS256`, `verify`), 1 MB response cap, and fail-closed outage handling (`FIND-SEC-001`). |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidator.kt` | Modified | Replaced unverified Base64 payload parsing with cryptographic `SignedJWT.parse` + Nimbus `RSASSAVerifier` verification against `GoogleJwksProvider` (`suspend fun validate(...)`), pinning `alg == RS256`, rejecting `none`/`HS256`/unsupported algorithms, inline `jwk`/`jku`/`x5u`/`crit` headers, and enforcing `iss`, `aud` (+ `azp`), `exp`, `iat`, `nbf`, `sub`, `nonce`, and `email`/`email_verified` claims strictly after cryptographic signature verification (`FIND-SEC-001`, `FIND-SEC-003`). |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGateway.kt` | Modified | Updated `requestSignIn()` to invoke `suspend` cryptographic `idTokenValidator.validate(...)` and remediated `signOut()` (`FIND-AUTH-001`) so volatile state is cleared unconditionally (including under `CancellationException`/`Exception`) while returning `AppResult.Failure(AppError.UnexpectedError(code = "CREDENTIAL_CLEAR_FAILED", ...))` if `credentialManagerAdapter.clearSession()` fails. |

---

## 4. Security & Unit Test Changes (`4` Files — Strictly `:infrastructure`)

| Path | Action | Summary of Coverage |
| :--- | :---: | :--- |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/TestGoogleRsaKeyFixtures.kt` | Added | RSA-2048 JWK keypair generation, JWKS JSON fixture helpers, real RS256/HS256/`alg=none`/weak-RSA-1024/custom-header JWT signers, and mock HTTPS `OkHttpClient` interceptors (`FIND-SEC-002`). |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidatorTest.kt` | Modified | Full cryptographic rewrite (`8` test methods): RS256 validation, payload/header tampering, wrong key, fake/corrupted signature, `none`/`HS256`/`ES256`/`PS256` rejection, inline `jwk`/`jku`/`crit` rejection, missing/unknown/duplicate `kid`, key rotation + rate limit, `Cache-Control`/`Expires`/`no-store`/`ETag`/`304` revalidation, malformed/empty/weak JWKS, network/HTTP/timeout/redirect fail-closed tests, and full claim checks (`iss`, `aud`, `azp`, `exp`, `iat`, `nbf`, `sub`, `nonce`, `email`, `email_verified`) (`FIND-SEC-002`). |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClientTest.kt` | Modified | Added strict HTTPS endpoint/path/port/userinfo validation tests and HTTPS interceptor tests covering HTTP `200`, `401`, `403`, `429`, `503`, and disallowed `302` redirects (`FIND-SEC-002`, `FIND-SEC-003`). |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGatewayAndMatchGuardTest.kt` | Modified | Replaced unsigned fake JWT strings with real RSA-2048 RS256-signed tokens (`9` test methods); added negative gateway tests for forged/HS256 signatures and JWKS outage fail-closed behavior; verified `signOut()` clears volatile state while truthfully surfacing `CREDENTIAL_CLEAR_FAILED` (`FIND-SEC-002`, `FIND-AUTH-001`). |

---

## 5. Governance Documentation Updates (`6` Files in `/PROJECT_STATE/`)

| Path | Action | Summary of Update |
| :--- | :---: | :--- |
| `PROJECT_STATE/MASTER_STATE.md` | Modified | Recorded `161885e9` verification, updated `P01-004` to `REMEDIATION IMPLEMENTED — PENDING VERIFICATION`, updated `P01-004R2` (`PATCH GENERATED — SYNC PENDING`), updated `CONF-005`/`CONF-006`, and preserved `P01-005`–`P01-007` as `NOT STARTED / LOCKED`. |
| `PROJECT_STATE/CURRENT_TASK.md` | Modified | Set active task to `P01-004R2` (`REMEDIATION IMPLEMENTED — PENDING VERIFICATION`), documented remediated vs open findings, and kept `P01-005` `NOT STARTED / LOCKED`. |
| `PROJECT_STATE/TASK_REGISTRY.md` | Modified | Updated `P01-004` row to `REMEDIATION IMPLEMENTED — PENDING VERIFICATION` with `EVID-P01-004R2` reference and kept `P01-005` `NOT STARTED (LOCKED)`. |
| `PROJECT_STATE/EVIDENCE_INDEX.md` | Modified | Updated `EVID-P01-004` sync note and added `EVID-P01-004R1` (`161885e9`) & `EVID-P01-004R2` evidence entries. |
| `PROJECT_STATE/DETAILED_PLAN.md` | Modified | Updated item 4 (`P01-004`) to reflect RS256/JWKS remediation and kept item 5 (`P01-005`) `NOT STARTED / LOCKED`. |
| `PROJECT_STATE/CHANGELOG.md` | Modified | Added `2026-12-16` `P01-004R2` release entry documenting security remediation, test verification, and unchanged boundaries. |

---

## 6. Generated `P01-004R2` Deliverables (`5` Files in `/PROJECT_STATE/`)

| Path | Included in `P01-004R2.patch`? | Purpose |
| :--- | :---: | :--- |
| `PROJECT_STATE/P01-004R2-EXECUTION-REPORT.md` | Yes | Technical, cryptographic, architecture, and governance execution report. |
| `PROJECT_STATE/P01-004R2-CHANGED-FILES.md` | Yes | Complete changed-files and untouched-artifact inventory (this file). |
| `PROJECT_STATE/P01-004R2-SECURITY-TEST-REPORT.md` | Yes | Security test matrix, JUnit XML verification (`48/48 PASS`), and verification boundaries. |
| `PROJECT_STATE/P01-004R2.patch` | No *(Patch Container)* | Exact unified Git diff relative to `161885e9af029f6294e3ecebc64f47a2c3beac44`, verified via `git apply --check`. |
| `PROJECT_STATE/P01-004R2-SHA256-MANIFEST.txt` | No *(Checksum Index)* | Exact SHA-256 digests and byte sizes for all modified/added files, deliverables, and `P01-004R2.patch`. |

---

## 7. Protected & Unchanged Artifacts Verification

The following protected artifacts remain **100% unmodified** relative to verified baseline `161885e9af029f6294e3ecebc64f47a2c3beac44`:
- **`P01-004R1` Audit Artifacts (Preserved Byte-for-Byte):**
  - `PROJECT_STATE/P01-004R1-SUPPLEMENTARY-AUDIT-REPORT.md` (`sha256: 5f6b044cb055fd6ba3db11252ad8c2b6252a37fe8acb7cfc182ccd214139de41`)
  - `PROJECT_STATE/P01-004R1-EVIDENCE-INDEX.md` (`sha256: 646b1a006da808ea5e81caa40c8f2f776370c351d38fa27e3be554ecd2659c05`)
- **Other Modules:** Zero edits to `:domain/**`, `:application/**`, `:app/**`.
- **Root & App Configs:** Zero edits to `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle.properties`, `metadata.json`, `.env.example`, `AndroidManifest.xml` (app or infrastructure), `debug.keystore`, `debug.keystore.base64`, or signing configurations.
- **Frozen Governance & Historical Artifacts:** Zero edits to `FINANCIAL_RULES.md`, `AI_GOVERNANCE.md`, `ARCHITECTURE.md`, `ARCHITECTURE_DECISION_LOG.md`, `DATA_STORAGE_CONTRACT.md`, `DRIVE_SYNC_RULES.md`, or historical `P00*` / `P01-001*` / `P01-002*` / `P01-003*` / `P01-004*` reports, patches, and manifests.
- **Scope Boundary:** Zero Firebase/Firestore/Room/DataStore/Gemini/`AppDataFolder` CRUD/`WriteQueue` code added; `P01-005`–`P01-007` remain `NOT STARTED / LOCKED`.


## Post-Sync Reconciliation Addendum (2026-12-17)

GitHub/main is confirmed at `4a372cce1b25f90f70e8f7a94b3bdac39e81392d`, parent `161885e9af029f6294e3ecebc64f47a2c3beac44`. GitHub compare confirms 1 commit ahead, 0 behind, with 22 changed paths. The P01-004R2 patch, manifest, reports, implementation and tests are present in that commit. The earlier `PATCH GENERATED — SYNC PENDING` export status described the pre-sync state and is superseded. This addendum does not independently reapply the patch or recompute manifest hashes.
