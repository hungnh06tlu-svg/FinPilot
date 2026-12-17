# P01-005 — CHANGED FILES INVENTORY

**Task ID:** `P01-005`  
**Task Title:** `Google Drive AppDataFolder Client, Manifest & Per-Space Persistence`  
**Canonical Repository:** `https://github.com/hungnh06tlu-svg/FinPilot` (`main`)  
**Verified Base Commit:** `8501c16e25125b19438bf70581ed8f78ab8d2114` (`2026-12-17T00:57:30Z`, parent `254e9fbac8a8dfdc4eeaf17f942c183a4cdadbd9`)  
**Export Status:** `PATCH GENERATED — SYNC PENDING` beyond `8501c16e25125b19438bf70581ed8f78ab8d2114`  
**Last Updated:** 2026-12-17  

---

## 1. Summary Overview

Because `P01-004 FINALIZATION` changes remained uncommitted locally in the AI Studio workspace beyond `GitHub/main` `8501c16e25125b19438bf70581ed8f78ab8d2114` when `P01-005` started, this inventory explicitly distinguishes:
1. **New/Modified `P01-005` Files** (target module `:infrastructure` + governance/report deliverables), and
2. **Pre-Existing Uncommitted `P01-004 FINALIZATION` Deltas** already present in the workspace relative to `8501c16e` (left completely untouched by `P01-005`).

| Scope | Modified | Added | Deleted | Total |
| :--- | :---: | :---: | :---: | :---: |
| **`P01-005` Production Code (`:infrastructure` main)** | 0 | 6 | 0 | **6** |
| **`P01-005` Unit & Security Tests (`:infrastructure` test)** | 1 | 5 | 0 | **6** |
| **Governance State Documents (`/PROJECT_STATE/`)** | 6 | 0 | 0 | **6** |
| **`P01-005` Deliverables (`/PROJECT_STATE/`)** | 0 | 3 | 0 | **3** *(+ `P01-005.patch` & `P01-005-SHA256-MANIFEST.txt`)* |
| **Pre-Existing Untouched `P01-004 FINALIZATION` Deltas (vs `8501c16e`, excluding patch/manifest containers)** | 7 | 10 | 0 | **17** |
| **Total Patched Workspace Files vs `8501c16e` (in `P01-005.patch`)** | **14** | **24** | **0** | **38** |

*Patch & Manifest Packaging Note:*
- `PROJECT_STATE/P01-005.patch` captures all **38** tracked workspace deltas relative to `8501c16e25125b19438bf70581ed8f78ab8d2114` (`14` modified + `24` added across `P01-004 FINALIZATION` and `P01-005`), excluding patch/checksum container files (`P01-004-FINAL.patch`, `P01-004-FINAL-SHA256-MANIFEST.txt`, `P01-005.patch`, `P01-005-SHA256-MANIFEST.txt`).
- `PROJECT_STATE/P01-005-SHA256-MANIFEST.txt` records `sha256sum -c` verifiable SHA-256 checksums for all **39** files (**38** patched files + `PROJECT_STATE/P01-005.patch`).
- Ephemeral container build/keystore artifacts (`debug.keystore`, `debug.keystore.base64`, `.build-outputs/`, `*/build/`) are excluded.

---

## 2. `P01-005` Production Source Files (`6` Added — Strictly `:infrastructure`)

| Path | Action | Summary of Implementation |
| :--- | :---: | :--- |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveAuthorizedSessionGate.kt` | Added | Pre-operation security gate enforcing all 7 fail-closed preconditions before every Drive I/O call (`signedInAccount != null`, `DRIVE_APPDATA_SCOPE` granted, non-blank signed-in email, Drive identity present, `AccountMatchStatus.MATCHED && isReadyForDriveIo`, volatile access token). |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveAppDataClient.kt` | Added | `DriveAppDataClient` port & `OkHttpDriveAppDataClient` targeting Google Drive API v3 (`https://www.googleapis.com/drive/v3/files` & `/upload/drive/v3/files`). Enforces `spaces=appDataFolder`, `'appDataFolder' in parents`, `parents == ["appDataFolder"]` on creation, HTTPS/host/port/path pinning, redirects disabled (`3xx` -> `ProtocolError`), paginated listing, `If-Match` conditional updates, bounded timeouts/payload limits, and zero token logging. |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/AppDataJsonCodec.kt` | Added | Deterministic sorted-key JSON serialization, validation, and integrity verification (`finpilot.manifest.v1` / `finpilot.space.v1`, `CURRENT_SCHEMA_VERSION = 1`, `SUPPORTED_MAX_SCHEMA_VERSION = 1`, API-24 UTC formatting, SHA-256 verification, cross-space & owner validation, future `schemaVersion > 1` `ConflictReason.SCHEMA_VERSION_TOO_NEW` fail-closed refusal without silent migration/overwrite, unknown/legacy manifest key preservation). |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveErrorMapper.kt` | Added | Maps Drive API HTTP (`400`, `401`, `403` rate-limit vs quota vs scope-missing, `404`, `409`/`412` remote revision conflict, `429`, `5xx`), network timeouts/`IOException`, and protocol violations into structured `:application` `AppError` types (`AuthorizationError`, `ConflictError`, `NetworkError`, `ValidationError`, `StorageError`, `UnexpectedError`). |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveManifestRepository.kt` | Added | Concrete `:infrastructure` implementation of `:application` `ManifestRepository` (`loadGlobalManifest`, `createGlobalManifest`, `updateGlobalManifest`, `getSpaceRegistryEntry`, `upsertSpaceRegistryEntry`, `removeSpaceRegistryEntry`, `setActiveSpace`) with fail-closed duplicate `manifest.json` rejection, revision monotonicity enforcement, and zero mutation outside `manifest.json`. |
| `infrastructure/src/main/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveSpaceRepository.kt` | Added | Concrete `:infrastructure` implementation of `:application` `SpaceRepository` (`createSpace`, `loadSpace`, `exists`, `fetchRemoteMetadata`, `updateSpace`, `deleteSpace`) enforcing `PortSpaceGuard`, `SpaceIsolationGuard`, `appProperties["finpilotSpaceId"]`, SHA-256 integrity checksums, `expectedRevision`/`expectedRemoteVersion`, and strict `SpaceDeletePrecondition` verification. |

---

## 3. `P01-005` Unit, Security & Boundary Tests (`6` Files — Strictly `:infrastructure`)

| Path | Action | Summary of Coverage |
| :--- | :---: | :--- |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/InfrastructureLayerBoundaryTest.kt` | Modified | Added `driveRepositoriesImplementApplicationPortsAndEnforceAppDataScope()` verifying port conformance (`ManifestRepository`, `SpaceRepository`), `appDataFolder`, `manifest.json`, and `drive.appdata` constants. |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/FakeDriveTestFixtures.kt` | Added | Deterministic test doubles (`FakeAuthSessionAndTokenProvider`, `InMemoryFakeDriveAppDataClient`) and OkHttp interceptor mock helpers. |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/OkHttpDriveAppDataClientTest.kt` | Added | `3` tests covering `appDataFolder` list pagination/get/download/multipart create/PATCH `If-Match` update/delete, rejection of non-`appDataFolder` parents (`0` HTTP calls), redirect/invalid-endpoint rejection, zero token leakage in logs, and `401`/`403`/`404`/`409`/`412`/`429`/`503`/malformed/timeout/`IOException` mappings. |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveAuthAndAppDataRestrictionTest.kt` | Added | `2` tests verifying signed-out, missing scope, revoked scope, mismatch, and unverified sessions block with `0` Drive calls, plus end-to-end `GoogleAuthGateway` + RSA-2048 RS256 ID token + `about.get` mismatch/match Drive authorization and zero token logging. |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveManifestRepositoryTest.kt` | Added | `3` tests covering missing/create/load/update/get/upsert/remove/setActiveSpace lifecycle, invalid `expectedManifestRevision`, non-increasing revision, cross-space upsert, invalid `activeSpaceId`, duplicate `manifest.json` rejection, corrupted JSON, future `schemaVersion > 1`, wrong `ownerAccountId`, bad optional checksum, and unknown/legacy key preservation. |
| `infrastructure/src/test/kotlin/com/hungnh06tlu/finpilot/infrastructure/drive/DriveSpaceRepositoryTest.kt` | Added | `2` tests covering create/load/exists/fetchRemoteMetadata/update/delete lifecycle, invalid/empty/wrong `SpaceDeletePrecondition`, cross-space `SpaceId` & nested payload mismatch, `payloadSha256` & content integrity tampering, malformed JSON, future `schemaVersion > 1` refusal without overwrite, and duplicate per-space file rejection. |

---

## 4. Governance Documentation Updates (`6` Files in `/PROJECT_STATE/`)

| Path | Action | Summary of Update |
| :--- | :---: | :--- |
| `PROJECT_STATE/MASTER_STATE.md` | Modified | Updated `P01-005` to `IMPLEMENTED — MOCKED/UNIT VERIFIED` (`66/66` PASS, `PATCH GENERATED — SYNC PENDING`), preserved `P01-004` as `IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`, and kept `P01-006`–`P01-007` `NOT STARTED / LOCKED`. |
| `PROJECT_STATE/CURRENT_TASK.md` | Modified | Transitioned active task record to `P01-005` (`IMPLEMENTED — MOCKED/UNIT VERIFIED`), documented open `FIND-EXT-001` gate, and locked `P01-006`–`P01-007`. |
| `PROJECT_STATE/TASK_REGISTRY.md` | Modified | Updated `P01-005` status with `EVID-P01-005`, kept `P01-004` at `IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`, and locked `P01-006`–`P01-007`. |
| `PROJECT_STATE/EVIDENCE_INDEX.md` | Modified | Appended `EVID-P01-005` while preserving all historical evidence (`EVID-P00-DOC-001`..`EVID-P01-004-FINAL`) intact. |
| `PROJECT_STATE/DETAILED_PLAN.md` | Modified | Updated header & Phase `P01` item 5 (`P01-005`) status while keeping `P01-004` pending live verification and `P01-006`–`P01-007` locked. |
| `PROJECT_STATE/CHANGELOG.md` | Modified | Prepended `[2026-12-17] — P01-005` entry preserving all prior entries intact. |

---

## 5. Generated `P01-005` Deliverables (`5` Files in `/PROJECT_STATE/`)

| Path | Included in `P01-005.patch`? | Purpose |
| :--- | :---: | :--- |
| `PROJECT_STATE/P01-005-CHANGED-FILES.md` | Yes | Complete changed-files and untouched-artifacts inventory (this file). |
| `PROJECT_STATE/P01-005-TEST-REPORT.md` | Yes | Detailed test matrix (`66/66` PASS across 4 Gradle modules + honest non-execution disclosures for live Drive API & device tests). |
| `PROJECT_STATE/P01-005-EXECUTION-REPORT.md` | Yes | Executive verification report covering contract conformance, security/isolation invariants, and scope boundary compliance. |
| `PROJECT_STATE/P01-005.patch` | No *(Patch Container)* | Exact unified Git diff against `8501c16e25125b19438bf70581ed8f78ab8d2114`, verified via `git apply --check`. |
| `PROJECT_STATE/P01-005-SHA256-MANIFEST.txt` | No *(Checksum Index)* | Exact SHA-256 digests (`sha256sum -c` compatible) for all `38` patched files + `P01-005.patch`. |

---

## 6. Pre-Existing Untouched `P01-004 FINALIZATION` Deltas (vs `8501c16e`) & Strictly Unchanged Protected Scopes

The following pre-existing workspace files (from uncommitted `P01-004 FINALIZATION` prior to `P01-005`) were **NOT** modified during `P01-005`:
- `PROJECT_STATE/ARCHITECTURE_DECISION_LOG.md` (`ADR-019`)
- `application/.../FinPilotApplicationApi.kt`, `SessionAuthApplicationService.kt`, `RepositoryPortsAndIsolationTest.kt`, `SessionAuthApplicationServiceTest.kt`
- `app/build.gradle.kts`, `app/src/main/res/values/strings.xml`, `MainActivity.kt`, `ActivityAuthHost.kt`, `FinPilotCompositionRoot.kt`, `SessionReadinessScreen.kt`, `ArchitectureBoundaryTest.kt`, `FinPilotCompositionRootTest.kt`, `SessionReadinessUiIntegrationTest.kt`
- `PROJECT_STATE/P01-004-FINAL-CHANGED-FILES.md`, `P01-004-FINAL-EXECUTION-REPORT.md`, `P01-004-FINAL-TEST-REPORT.md`, `P01-004-FINAL.patch`, `P01-004-FINAL-SHA256-MANIFEST.txt`

The following scopes remain **100% byte-for-byte identical** to `8501c16e25125b19438bf70581ed8f78ab8d2114`:
- **`:domain/**`:** Zero edits to pure domain types or `SpaceIsolationGuard`.
- **Gradle & Root Configs:** Zero `P01-005` edits to `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `infrastructure/build.gradle.kts`, `metadata.json`, `.env.example`, `AndroidManifest.xml`, or signing configurations.
- **Frozen Governance Docs:** Zero edits to `FINANCIAL_RULES.md`, `AI_GOVERNANCE.md`, `ARCHITECTURE.md`, `DATA_STORAGE_CONTRACT.md`, `DRIVE_SYNC_RULES.md`, `ADR-001`–`ADR-018`, or historical `P00`–`P01-004R2` deliverables.
- **Locked Future Tasks (`P01-006`–`P01-007`):** Zero serialized write queue, exponential backoff retry, `clientMutationId`, `BackupRepository` implementation, Room, DataStore, Firebase, or Gemini implementations exist.
