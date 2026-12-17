# P01-005 — TEST & VERIFICATION REPORT

**Task ID:** `P01-005` — `Google Drive AppDataFolder Client, Manifest & Per-Space Persistence`  
**Verified Base Commit:** `8501c16e25125b19438bf70581ed8f78ab8d2114` (`GitHub/main`)  
**Overall Automated Verification Status:** **`66/66` AUTOMATED TESTS PASS** (`0` failures, `0` errors, `0` skipped)  
**Overall Real-Environment Status:** **`MOCKED/UNIT VERIFIED — LIVE GOOGLE DRIVE & REAL DEVICE E2E PENDING (`FIND-EXT-001`)`**  
**Report Date:** 2026-12-17  

---

## 1. Execution Summary by Verification Category

| Category | Executed? | Result | Scope & Conditions |
| :--- | :---: | :---: | :--- |
| **Pure JVM Domain Unit Tests (`:domain:test`)** | **YES** | **9/9 PASS** | Pure `kotlin-stdlib` JVM tests (`DomainBaseTypesTest` `5`, `SpaceIsolationGuardTest` `3`, `DomainLayerBoundaryTest` `1`). |
| **Pure JVM Application Tests (`:application:test`)** | **YES** | **16/16 PASS** | `:application` is configured as `org.jetbrains.kotlin.jvm`, so its Gradle task is `:application:test` (not `:application:testDebugUnitTest`). Covers `ApplicationLayerBoundaryTest` (`1`), `ApplicationContractsTest` (`7`), `RepositoryPortsAndIsolationTest` (`5`), `SessionAuthApplicationServiceTest` (`3`). |
| **Infrastructure Unit, Crypto & Mocked Drive Tests (`:infrastructure:testDebugUnitTest`)** | **YES** | **31/31 PASS** | Executed on JVM + Robolectric (`@Config(sdk = [36])` for Android `org.json`). Covers `P01-004R2` auth/RS256/JWKS tests (`19`) + `InfrastructureLayerBoundaryTest` (`2`) + `P01-005` Drive `AppDataFolder` tests (`10`) using `InMemoryFakeDriveAppDataClient`, OkHttp mock interceptors, and ephemeral RSA-2048 keys. |
| **App Architecture & Robolectric UI Integration (`:app:testDebugUnitTest`)** | **YES** | **10/10 PASS** | Covers `ArchitectureBoundaryTest` (`4`), `ExampleUnitTest` (`1`), `ExampleRobolectricTest` (`1`), `FinPilotCompositionRootTest` (`3`), `SessionReadinessUiIntegrationTest` (`1`). |
| **Applet & Android APK Build (`compile_applet` + `:app:assembleDebug`)** | **YES** | **PASS** | `compile_applet` succeeded (`Build succeeded - the applet is compiled`); full `:app:assembleDebug` built cleanly (`BUILD SUCCESSFUL`). |
| **Instrumentation Test Compilation (`:app:compileDebugAndroidTestKotlin`)** | **YES** | **PASS** | `:app:compileDebugAndroidTestKotlin` compiled cleanly (`BUILD SUCCESSFUL`). |
| **Instrumented AndroidTest Execution (`connectedDebugAndroidTest`)** | **NO** | **NOT EXECUTED** | No Android emulator or `adb` runtime exists inside the container. |
| **Live Google Drive `AppDataFolder` API E2E** | **NO** | **NOT EXECUTED** | Real Google Drive API v3 endpoints (`www.googleapis.com/drive/v3/files`) were NOT called; network/protocol paths used local OkHttp mock interceptors and fakes (`FIND-EXT-001`). |
| **Real-Device Google Play Services OAuth E2E (`P01-004`)** | **NO** | **NOT EXECUTED** | External Google Cloud OAuth Client IDs and real Play Services device/emulator are required (`FIND-EXT-001`). |

---

## 2. Exact Commands Run & Observed Outcomes

1. **`compile_applet`:**
   - **Result:** `Build succeeded - the applet is compiled`
2. **Full Multi-Module Unit Test & Debug APK Build:**
   ```bash
   JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser" ./gradlew :domain:test :application:test :infrastructure:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --no-daemon --rerun-tasks --console=plain
   ```
   - **Result:** `BUILD SUCCESSFUL in 1m 56s` (`86 actionable tasks: 86 executed`), **66 tests executed, 0 failures, 0 errors, 0 skipped**.
   - **Module Task Note:** `:application` applies the `org.jetbrains.kotlin.jvm` plugin (not `com.android.library`), so its test task is `:application:test` rather than `:application:testDebugUnitTest`.
3. **AndroidTest Kotlin Compilation Check:**
   ```bash
   JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser" ./gradlew :app:compileDebugAndroidTestKotlin --no-daemon --console=plain
   ```
   - **Result:** `BUILD SUCCESSFUL in 17s` (`1` executed, `44` up-to-date).

---

## 3. Per-Class JUnit XML Breakdown (`66/66 PASS`)

### `:domain:test` (`9/9 PASS`)
| Test Class | Passed | Failed | Skipped |
| :--- | :---: | :---: | :---: |
| `com.hungnh06tlu.finpilot.domain.DomainLayerBoundaryTest` | 1 | 0 | 0 |
| `com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationGuardTest` | 3 | 0 | 0 |
| `com.hungnh06tlu.finpilot.domain.model.DomainBaseTypesTest` | 5 | 0 | 0 |

### `:application:test` (`16/16 PASS`)
| Test Class | Passed | Failed | Skipped |
| :--- | :---: | :---: | :---: |
| `com.hungnh06tlu.finpilot.application.ApplicationLayerBoundaryTest` | 1 | 0 | 0 |
| `com.hungnh06tlu.finpilot.application.contract.ApplicationContractsTest` | 7 | 0 | 0 |
| `com.hungnh06tlu.finpilot.application.port.RepositoryPortsAndIsolationTest` | 5 | 0 | 0 |
| `com.hungnh06tlu.finpilot.application.service.SessionAuthApplicationServiceTest` | 3 | 0 | 0 |

### `:infrastructure:testDebugUnitTest` (`31/31 PASS`)
| Test Class | Passed | Failed | Skipped | Scope |
| :--- | :---: | :---: | :---: | :--- |
| `com.hungnh06tlu.finpilot.infrastructure.InfrastructureLayerBoundaryTest` | 2 | 0 | 0 | `P01-001` + `P01-005` port/scope boundary assertions |
| `com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthGatewayAndMatchGuardTest` | 9 | 0 | 0 | `P01-004R2` auth/match/signOut tests |
| `com.hungnh06tlu.finpilot.infrastructure.auth.GoogleIdTokenValidatorTest` | 8 | 0 | 0 | `P01-004R2` RSA-2048 RS256/JWKS tests |
| `com.hungnh06tlu.finpilot.infrastructure.auth.OkHttpDriveAboutApiClientTest` | 2 | 0 | 0 | `P01-004R2` `about.get` HTTPS/no-redirect tests |
| `com.hungnh06tlu.finpilot.infrastructure.drive.DriveAuthAndAppDataRestrictionTest` | 2 | 0 | 0 | `P01-005` auth gate fail-closed + `GoogleAuthGateway` mismatch/match E2E with RS256 + mock HTTP |
| `com.hungnh06tlu.finpilot.infrastructure.drive.DriveManifestRepositoryTest` | 3 | 0 | 0 | `P01-005` `manifest.json` CRUD, active space, revisions, corruption, schemaVersion & unknown-key preservation |
| `com.hungnh06tlu.finpilot.infrastructure.drive.DriveSpaceRepositoryTest` | 2 | 0 | 0 | `P01-005` `space_<id>.json` CRUD, `PortSpaceGuard`/nested checks, SHA-256 integrity, preconditions, duplicate/corruption |
| `com.hungnh06tlu.finpilot.infrastructure.drive.OkHttpDriveAppDataClientTest` | 3 | 0 | 0 | `P01-005` Drive v3 REST query/multipart `appDataFolder`, redirect/endpoint rejections, HTTP `401`/`403`/`404`/`409`/`412`/`429`/`5xx`/timeout mapping, zero token logging |

### `:app:testDebugUnitTest` (`10/10 PASS`)
| Test Class | Passed | Failed | Skipped |
| :--- | :---: | :---: | :---: |
| `com.hungnh06tlu.finpilot.ArchitectureBoundaryTest` | 4 | 0 | 0 |
| `com.hungnh06tlu.finpilot.ExampleRobolectricTest` | 1 | 0 | 0 |
| `com.hungnh06tlu.finpilot.ExampleUnitTest` | 1 | 0 | 0 |
| `com.hungnh06tlu.finpilot.FinPilotCompositionRootTest` | 3 | 0 | 0 |
| `com.hungnh06tlu.finpilot.SessionReadinessUiIntegrationTest` | 1 | 0 | 0 |

---

## 4. `P01-005` Security & Invariant Test Scenarios Verified (Mocked / Unit)

1. **`appDataFolder`-Only Enforcement:**
   - `listFiles` pins `spaces=appDataFolder` and `q = name = '<file>' and 'appDataFolder' in parents and trashed = false` with pagination (`pageToken`).
   - `createJsonFile` rejects any `parents != listOf("appDataFolder")` before issuing any HTTP call (`0` requests sent).
   - Non-HTTPS, non-`www.googleapis.com`, unexpected port/path endpoints and `3xx` redirects fail closed (`ProtocolError`).
2. **Pre-Operation Auth & Account-Match Fail-Closed Gate:**
   - Signed-out (`NOT_SIGNED_IN`), missing `drive.appdata` (`DRIVE_SCOPE_MISSING`), revoked/expired scope (`SESSION_EXPIRED`), mismatched Drive account (`ACCOUNT_MISMATCH`), and `UNVERIFIED` status all fail before touching `DriveAppDataClient` (`0` HTTP/fake Drive calls).
   - End-to-end verification with real `GoogleAuthGateway` + ephemeral RSA-2048 RS256 ID token + mocked `about.get` confirms mismatch blocks all manifest/space calls and matching email authorizes `Bearer <token>` calls without leaking tokens into diagnostic logs.
3. **Manifest & Space Schema, Checksum & Isolation:**
   - Rejects malformed JSON, wrong `format`, future `schemaVersion > 1` (`ConflictReason.SCHEMA_VERSION_TOO_NEW` without silent downgrade/overwrite), wrong `ownerAccountId`, missing/mismatched `activeSpaceId`, non-increasing `manifestRevision`, duplicate `manifest.json` or `space_<id>.json`, tampered `payloadSha256`/`integrity.sha256Checksum`, cross-space `SpaceId` mismatch (including nested `space`/`accounts`/`categories`/`transactions`), and missing/empty/mismatched `SpaceDeletePrecondition`.
   - Preserves unknown/legacy root and per-space keys in `manifest.json` across `updateGlobalManifest` / `upsertSpaceRegistryEntry` / `setActiveSpace` round-trips.
