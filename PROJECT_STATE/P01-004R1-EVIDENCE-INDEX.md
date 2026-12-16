# P01-004R1 EVIDENCE INDEX — FinPilot

**Audit ID:** `P01-004R1`  
**Audit Date:** 2026-12-16  
**Audited GitHub/main HEAD:** `381eb0c1aacf38c96abf57ad7a2bc2bd52638901` (`2026-12-16T05:26:46Z`)  
**Pre-P01-004 Baseline:** `3fcec5b1d316f539cdb5c30050a98087a9de2028` (`2026-12-16T04:17:09Z`, parent `f0acb3e72fa1b272a4f49b52c270a6147c1531b5`)

---

## 1. GitHub Commits & Refs Verified
- `https://github.com/hungnh06tlu-svg/FinPilot` (`refs/heads/main`):
  - **HEAD:** `381eb0c1aacf38c96abf57ad7a2bc2bd52638901` — `feat(deps): add Google Play Services Auth dependencies` (`26` changed paths; `153/153` tracked tree blobs matched local workspace 100%).
  - **Parent / Pre-P01-004 Baseline:** `3fcec5b1d316f539cdb5c30050a98087a9de2028` — `docs(state): reconcile P01-003 GitHub sync status`.
  - **Prior Ancestor:** `f0acb3e72fa1b272a4f49b52c270a6147c1531b5` — `feat(state): complete P01-003 repository interfaces and task registry`.

---

## 2. Files Inspected During Audit

### Governance & Architecture Documents (`/PROJECT_STATE/`)
- `PROJECT_STATE/MASTER_STATE.md`
- `PROJECT_STATE/CURRENT_TASK.md`
- `PROJECT_STATE/TASK_REGISTRY.md`
- `PROJECT_STATE/EVIDENCE_INDEX.md`
- `PROJECT_STATE/DETAILED_PLAN.md`
- `PROJECT_STATE/CHANGELOG.md`
- `PROJECT_STATE/AI_GOVERNANCE.md`
- `PROJECT_STATE/ARCHITECTURE.md`
- `PROJECT_STATE/ARCHITECTURE_DECISION_LOG.md`
- `PROJECT_STATE/DRIVE_SYNC_RULES.md`
- `PROJECT_STATE/DATA_STORAGE_CONTRACT.md`
- `PROJECT_STATE/P01-004-EXECUTION-REPORT.md`
- `PROJECT_STATE/P01-004-CHANGED-FILES.md`
- `PROJECT_STATE/P01-004.patch`
- `PROJECT_STATE/P01-004-SHA256-MANIFEST.txt`

### Build, Manifest & Application Contracts
- `gradle/libs.versions.toml`
- `app/build.gradle.kts`
- `application/build.gradle.kts`
- `infrastructure/build.gradle.kts`
- `infrastructure/src/main/AndroidManifest.xml`
- `app/src/main/AndroidManifest.xml`
- `application/src/main/kotlin/com/hungnh06tlu/finpilot/application/port/AuthGateway.kt`
- `application/src/main/kotlin/com/hungnh06tlu/finpilot/application/port/PortModels.kt`
- `application/src/main/kotlin/com/hungnh06tlu/finpilot/application/contract/ContractResult.kt`
- `application/src/main/kotlin/com/hungnh06tlu/finpilot/application/contract/ContractModels.kt`

### `:infrastructure` Auth Implementation & Tests
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthConfig.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidator.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AuthClientPorts.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AndroidCredentialManagerAdapter.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/PlayServicesDriveAuthorizationAdapter.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClient.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AccountMatchGuard.kt`
- `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGateway.kt`
- `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidatorTest.kt`
- `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClientTest.kt`
- `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGatewayAndMatchGuardTest.kt`
- `application/src/test/kotlin/com/hungnh06tlu/finpilot/application/port/RepositoryPortsAndIsolationTest.kt`
- `app/src/test/java/com/hungnh06tlu/finpilot/ArchitectureBoundaryTest.kt`

---

## 3. Exact Code Evidence Locations

| Topic | File & Lines | Observed Fact |
| :--- | :--- | :--- |
| No cryptographic signature check (`FIND-SEC-001`) | `GoogleIdTokenValidator.kt:36–95` | Splits JWT into 3 parts, decodes header/payload Base64URL, checks `alg != "none"`, never verifies `segments[2]` signature, never reads `kid`, never fetches/validates Google JWKS. |
| Premature trust of `email_verified` (`FIND-SEC-001`) | `GoogleAuthGateway.kt:55–86` | Uses `validated.emailVerified` and `validated.email` from unsigned/unverified JWT decode to populate `VolatileSessionState` and feed `AccountMatchGuard`. |
| Missing `alg == "RS256"` / `iat` / `nbf` / HTTPS checks (`FIND-SEC-003`) | `GoogleIdTokenValidator.kt:46–85`, `GoogleAuthConfig.kt:15,20` | `alg` allows non-`RS256` values; `iat`/`nbf` absent; `driveAboutEndpointUrl` only checks `isNotBlank()`. |
| Missing signature rejection tests (`FIND-SEC-002`) | `GoogleIdTokenValidatorTest.kt:122–132` | `buildFakeJwt` uses `signature = "sig-bytes"`, proving invalid signatures pass rather than fail; no RS256/`kid`/JWKS tests exist. |
| Separate flows & strict scope | `AndroidCredentialManagerAdapter.kt:39–55`, `PlayServicesDriveAuthorizationAdapter.kt:38–42` | Sign-In requests only Google ID token (`GetGoogleIdOption` / `GetSignInWithGoogleOption`); Drive authorization requests only `Scope("https://www.googleapis.com/auth/drive.appdata")`. |
| Non-conflation of `sub` vs `permissionId` | `AccountMatchGuard.kt:23–95` | Compares normalized `signedInAccount.email` (`emailVerified == true`) vs `driveAboutUser.emailAddress`; never compares `sub` to `permissionId`; blocks `UNVERIFIED` & `MISMATCH`. |
| Drive I/O & cache write gating | `GoogleAuthGateway.kt:200–424` | `requireAuthorizedAccessToken()` requires `GRANTED` + `MATCHED` + `isReadyForDriveIo`; wipes token & sets `sessionCacheWriteBlocked = true` on mismatch/revocation/account switch/sign-out. |
| `signOut()` error swallowing (`FIND-AUTH-001`) | `GoogleAuthGateway.kt:354–364` | Clears volatile state safely, but returns `AppResult.Success(Unit)` even if `clearSession()` fails. |
| Sync documentation contradiction (`FIND-SYNC-001`) | `MASTER_STATE.md:5,15,47,60`, `CURRENT_TASK.md:6,25`, `TASK_REGISTRY.md:5,42`, `EVIDENCE_INDEX.md:213`, `DETAILED_PLAN.md:41`, `CHANGELOG.md:9`, `P01-004-EXECUTION-REPORT.md:81` | All state `PATCH GENERATED — SYNC PENDING` beyond `3fcec5b` despite commit `381eb0c` already existing on `GitHub/main`. |

---

## 4. Test & Build Evidence (Executed Read-Only in Audit Session)

- **Command Executed:**
  `JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser" ./gradlew :domain:test :application:test :infrastructure:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon --rerun-tasks --console=plain`
- **Result:** `BUILD SUCCESSFUL in 1m 45s` (`83 actionable tasks: 83 executed`).
- **JUnit XML Verification (`41/41 PASS`, `0` fail, `0` error, `0` skip):**
  - `:domain:test`: `9/9 PASS` (`DomainLayerBoundaryTest`: `1`, `SpaceIsolationGuardTest`: `3`, `DomainBaseTypesTest`: `5`)
  - `:application:test`: `13/13 PASS` (`ApplicationLayerBoundaryTest`: `1`, `ApplicationContractsTest`: `7`, `RepositoryPortsAndIsolationTest`: `5`)
  - `:infrastructure:testDebugUnitTest`: `13/13 PASS` (`InfrastructureLayerBoundaryTest`: `1`, `GoogleIdTokenValidatorTest`: `3`, `OkHttpDriveAboutApiClientTest`: `1`, `GoogleAuthGatewayAndMatchGuardTest`: `8`)
  - `:app:testDebugUnitTest`: `6/6 PASS` (`ArchitectureBoundaryTest`: `4`, `ExampleRobolectricTest`: `1`, `ExampleUnitTest`: `1`)
- **Gradle Dependency Graph Verification:**
  - `./gradlew :domain:dependencies --configuration compileClasspath :application:dependencies --configuration compileClasspath :app:dependencies --configuration debugCompileClasspath --no-daemon --console=plain`
  - Confirmed `:domain` (`kotlin-stdlib:2.4.21` only), `:application` (`project :domain` + `kotlin-stdlib:2.4.21`), `:app` (`project :application` only).
- **Out-of-Scope Code Grep:** Confirmed zero implementations of Firebase, Firestore, Room, DataStore, Gemini, `AppDataFolder` file CRUD, `WriteQueue`, or legacy `GoogleSignIn` (`com.google.android.gms.auth.api.signin`) across `src/main`.
- **Unverified Runtime Flows (`NOT VERIFIED`):** Live Play Services `CredentialManager.getCredential()`, `AuthorizationClient.authorize()` `PendingIntent` resolution, and live `https://www.googleapis.com/drive/v3/about` TLS requests (no Google Cloud OAuth Client IDs configured; container lacks Play Services interactive runtime).

---

## 5. Patch & SHA-256 Hash Verification Status

- **Patch Byte-for-Byte Match:** `git diff --binary 3fcec5b1d316f539cdb5c30050a98087a9de2028..381eb0c1aacf38c96abf57ad7a2bc2bd52638901 -- . ':!PROJECT_STATE/P01-004.patch' ':!PROJECT_STATE/P01-004-SHA256-MANIFEST.txt'` == `PROJECT_STATE/P01-004.patch` (`135,859` bytes, `MATCH = True`).
- **Patch Applicability (`git apply --check`):** `PASS` against clean checkout of `3fcec5b1d316f539cdb5c30050a98087a9de2028`.
- **SHA-256 Manifest Verification (`25/25 VERIFIED` from live `GitHub/main` `381eb0c` raw bytes):**
  - `3366bcece4f822c9c315d7f2b888fd1939623d161ab2136c9e086dfb4a881a59` `PROJECT_STATE/CHANGELOG.md` — **VERIFIED**
  - `b87c0d728ee3b7e8be78072c40ddc7f42b96e0f8ab147675a7162b533a6eb65a` `PROJECT_STATE/CURRENT_TASK.md` — **VERIFIED**
  - `71a382bc5419627af76d5377e17bc38360b772462ca7689e37b5296432e9baab` `PROJECT_STATE/DETAILED_PLAN.md` — **VERIFIED**
  - `1111235168e9444d199b7292a85207bf4352a998c46fc1cc6d4aef405cbca342` `PROJECT_STATE/EVIDENCE_INDEX.md` — **VERIFIED**
  - `623c39768364bb7d18a899dc2fc368f0a6d54e0130a2b38641d6633d85f5e9f7` `PROJECT_STATE/MASTER_STATE.md` — **VERIFIED**
  - `d593f78d0a20e3b298cf78bd8c3b4b007d4422a2d94943cb25ffa4c6c0e1af86` `PROJECT_STATE/P01-004-CHANGED-FILES.md` — **VERIFIED**
  - `1c3624703cdbf802cec2f514961b32cda410aa354170b3e405a9f14584500009` `PROJECT_STATE/P01-004-EXECUTION-REPORT.md` — **VERIFIED**
  - `61103c49ca193d1f321514c3a53d9be647901b686d710a033cd1c9da674968c8` `PROJECT_STATE/TASK_REGISTRY.md` — **VERIFIED**
  - `0b9b8795ac9d92a969dc4022db3dc2d1a26c9e7cb9e4878211c850bb8c8c965e` `application/src/main/kotlin/com/hungnh06tlu/finpilot/application/port/PortModels.kt` — **VERIFIED**
  - `40e2b26598691efe5761c789791ef747b48b34c66f786e6647f2bfd144e7223a` `application/src/test/kotlin/com/hungnh06tlu/finpilot/application/port/RepositoryPortsAndIsolationTest.kt` — **VERIFIED**
  - `995c837e5cf3291d0937e541451dea43850d39f94a577b545dd8e66f29d6f4da` `gradle/libs.versions.toml` — **VERIFIED**
  - `523305e87473553c6a502917aba78184790da6f4899d2201511014692b90e2b0` `infrastructure/build.gradle.kts` — **VERIFIED**
  - `49bc3ab43645f1a732cb19dd1f66bca6537b129ae5268fb4bb129e8d7e6fae88` `infrastructure/src/main/AndroidManifest.xml` — **VERIFIED**
  - `0a995569849efee164419f14a53a5a6ccf10f1fbb44f2baa8e23416e1bf13c00` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AccountMatchGuard.kt` — **VERIFIED**
  - `e25e2c9400497a11d15760a0988b202ca62b9a87cb46f0463fc0173960c9f7ab` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AndroidCredentialManagerAdapter.kt` — **VERIFIED**
  - `fba1dd8f98f8fc49d6ab0e5f9b330e87a85f379fb12163b505e8d7ce8225bc12` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/AuthClientPorts.kt` — **VERIFIED**
  - `f8cc9d912545a3d7434c1df72249634264dd09393b1da73758e82c424a7edc8a` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthConfig.kt` — **VERIFIED**
  - `7fc0fe062d99c872ea7066d93808c6914af2f0c175ce37d8371996cfdf5c6c7a` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGateway.kt` — **VERIFIED**
  - `6aa76aafa3d61491cb7b361d22a36070b5fe38f40b3124b48da6a6a25570930b` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidator.kt` — **VERIFIED**
  - `67cb5845e6ed71a25a2c1f43c3384edb284085cd6183450d3331028e34956a9c` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClient.kt` — **VERIFIED**
  - `11e8ed78316ecce53626117ac551263fa07568af8964114fe253a92162cc3ac5` `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/PlayServicesDriveAuthorizationAdapter.kt` — **VERIFIED**
  - `bea16c55e8f4997349dcb965562db9ac8a6c52e9a628f6ddf3dd5abc429861c2` `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleAuthGatewayAndMatchGuardTest.kt` — **VERIFIED**
  - `b221f556a6affce2846f1c9a0a7895a85abaaad5ac47da13397e34a79ae18ef0` `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/GoogleIdTokenValidatorTest.kt` — **VERIFIED**
  - `b7d3fb76907472ab6934fb9d72031ba125c19c234c6cc99e9d27d4fdf7ccebbb` `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/auth/OkHttpDriveAboutApiClientTest.kt` — **VERIFIED**
  - `266809bbb9e6d7f08beebeeb07536e88b5955bdb6a734ad70fd5797c9bf8331e` `PROJECT_STATE/P01-004.patch` — **VERIFIED**
- **Unlisted self-file:** `PROJECT_STATE/P01-004-SHA256-MANIFEST.txt` exists on `GitHub/main` (`381eb0c`) and matches local workspace byte-for-byte (`153/153` tree match), though naturally omitted from its own hash list.
