# CURRENT TASK — FinPilot

**Active Task ID:** `P01-005`  
**Title:** `Google Drive AppDataFolder Client, Manifest & Per-Space Persistence`  
**Phase:** `P01 — Project and Storage Foundation`  
**Status:** **`IMPLEMENTED — MOCKED/UNIT VERIFIED`** *(`PATCH GENERATED — SYNC PENDING` beyond verified `GitHub/main` baseline `8501c16e25125b19438bf70581ed8f78ab8d2114`; `66/66` automated tests PASS across `:domain:test`, `:application:test`, `:infrastructure:testDebugUnitTest`, `:app:testDebugUnitTest`; `compile_applet` PASS; `:app:assembleDebug` PASS; live Google Drive API / device verification pending `FIND-EXT-001`; `P01-004` remains `IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`; `P01-006`–`P01-007` `NOT STARTED / LOCKED`)*  
**Last Updated:** 2026-12-17  

---

## 1. Handoff Context

- Phase `P00` and `P01-001`..`P01-003-FINAL-SYNC` (`3fcec5b1d316f539cdb5c30050a98087a9de2028`) are **`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`**.
- `P01-004` (`381eb0c1`), `P01-004R1` (`161885e9`), `P01-004R2` (`4a372cce`), and `P01-004R2-FINAL-RECONCILIATION` (`8501c16e25125b19438bf70581ed8f78ab8d2114`) are synced on `GitHub/main`; `P01-004 FINALIZATION` (`ADR-019` + composition root) remains uncommitted locally (`PATCH GENERATED — SYNC PENDING` beyond `8501c16e`) and **`P01-004` remains `IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`**.
- **`P01-005` Implemented (against verified `GitHub/main` baseline `8501c16e25125b19438bf70581ed8f78ab8d2114`, strictly inside `:infrastructure`):**
  - `DriveAuthorizedSessionGate`: Fail-closed pre-operation auth gate enforcing all 7 security preconditions before every Drive `AppDataFolder` call (`signedInAccount != null`, `DRIVE_APPDATA_SCOPE` granted, non-blank signed-in email, Drive identity present, `AccountMatchStatus.MATCHED && isReadyForDriveIo`, volatile access token).
  - `DriveAppDataClient` + `OkHttpDriveAppDataClient`: Google Drive API v3 `appDataFolder` transport (`https://www.googleapis.com/drive/v3/files` & `/upload/drive/v3/files`), HTTPS/host/port/path validation, redirects disabled (`3xx` -> `ProtocolError`), paginated `listFiles`, `getFileMetadata`, `downloadFileContent`, `createJsonFile` (`parents == ["appDataFolder"]` strictly enforced), `updateJsonFile` (`If-Match` / metadata revision support), `deleteFile`, bounded timeouts & payload sizes, and zero token logging.
  - `AppDataJsonCodec` & `DriveErrorMapper`: Deterministic sorted-key JSON codec (`finpilot.manifest.v1` / `finpilot.space.v1`, `CURRENT_SCHEMA_VERSION = 1`, `SUPPORTED_MAX_SCHEMA_VERSION = 1`, API-24 UTC formatting, SHA-256 checksum verification, cross-space & owner verification, future `schemaVersion` rejection via `ConflictReason.SCHEMA_VERSION_TOO_NEW` without silent migration/overwrite, unknown/legacy manifest field preservation) and structured HTTP/network/protocol error mapper (`401`/`403` scope vs rate vs quota/`404`/`409`/`412`/`429`/`5xx`/timeouts).
  - `DriveManifestRepository` & `DriveSpaceRepository`: Concrete adapters implementing `:application` `ManifestRepository` and `SpaceRepository` ports over `DriveAppDataClient`, `DriveAuthorizedSessionGate`, `AppDataJsonCodec`, `PortSpaceGuard`, and `SpaceIsolationGuard`.
  - Unit & security test suites (`FakeDriveTestFixtures`, `OkHttpDriveAppDataClientTest`, `DriveAuthAndAppDataRestrictionTest`, `DriveManifestRepositoryTest`, `DriveSpaceRepositoryTest`, plus expanded `InfrastructureLayerBoundaryTest`) verified **`66/66` automated tests PASS** (`:domain:test` `9/9`, `:application:test` `16/16`, `:infrastructure:testDebugUnitTest` `31/31`, `:app:testDebugUnitTest` `10/10`), `compile_applet` PASS, `:app:assembleDebug` PASS, `:app:compileDebugAndroidTestKotlin` PASS.
- Zero `P01-005` edits to `:domain`, `:application`, `:app`, Gradle dependencies, `metadata.json`, `FINANCIAL_RULES.md`, or frozen ADRs; zero `P01-006` features (write queue, backoff retry, `clientMutationId`, backup/restore, Room/DataStore).
- `P01-006` and `P01-007` MUST REMAIN **`NOT STARTED / LOCKED`**.

---

## 2. Unresolved Findings & Open Gates

1. **`FIND-ARCH-001` (`RESOLVED` Locally — Sync Pending):** `ADR-019` recorded and `FinPilotCompositionRoot` wired (`PATCH GENERATED — SYNC PENDING` beyond `8501c16e`).
2. **`FIND-EXT-001` (`OPEN` — External Google Cloud & Real-Device Gate):** Google Cloud OAuth Android/Web Client IDs, signing SHA-1 registration, interactive Play Services `CredentialManager` / `AuthorizationClient` / `about.get` (`P01-004`), and live Google Drive `AppDataFolder` API E2E verification (`P01-005`) cannot run inside the headless AI Studio container and remain open for owner execution.
3. **`CONF-004` (`DEFERRED`):** Concrete local cache evaluation (`Room` vs `DataStore` vs none) remains `DEFERRED` to `P01-006`.

---

## 3. Next Gate (No Automatic Task Start)
- Synchronize `PROJECT_STATE/P01-005.patch` onto `GitHub/main` (`8501c16e25125b19438bf70581ed8f78ab8d2114`), complete external Google Cloud OAuth configuration & live-device Play Services + Drive `AppDataFolder` E2E verification, and await explicit owner authorization.
- `P01-006` (Serialized Write Queue, Conflict Detection, Retry & Backup Design) and `P01-007` remain **`NOT STARTED / LOCKED`** and MUST NOT start without separate explicit owner authorization.
