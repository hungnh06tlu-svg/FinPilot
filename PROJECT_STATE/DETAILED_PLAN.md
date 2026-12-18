# DETAILED PLAN — FinPilot

**Document ID:** P00-PLAN  
**Phase:** P01 — Project and Storage Foundation  
**Task:** P01-005R1 — Post-Sync Governance Reconciliation (`772f331`)  
**Status:** `P01-004 & P01-005 SYNCED AT 772f331 — PENDING LIVE INTEGRATION VERIFICATION` (`P01-005R1` `PATCH GENERATED — SYNC PENDING` beyond `772f331`; `P01-006`–`P01-007` `NOT STARTED / LOCKED`)  
**Last Updated:** 2026-12-17  

---

## Workstream Convention

Every phase separates tasks into:
- **Governance / QA Workstream:** Audits, state updates, compliance checks.
- **Core Workstream (Domain + Application + Infrastructure):** Pure business rules, contracts, Drive/GIS infrastructure, and headless tests.
- **UI Workstream (Presentation):** Compose UI, navigation, forms, charts, consuming ONLY the Application API / UI Contract.

---

## Phase P00 — Foundation *(`COMPLETE`)*
- **P00-DOC-001 (Governance):** Foundation Documentation Consolidation — initial creation of the 17 `/PROJECT_STATE/` governance documents.
- **GOV-REPO-002 (Governance):** Canonical Repository Reconciliation — read-only audit against `https://github.com/hungnh06tlu-svg/FinPilot` (`main`).
- **P00-DOC-002 (Governance):** Canonical Identity & Platform Reconciliation — standardized `FinPilot`, `finpilot.*.v1`, Android Kotlin + Jetpack Compose (`ADR-018`), Android non-authoritative cache, and synced to `GitHub/main` (`8381cfe0469ca6e8743e425e49ed04d58a77e293`).
- **P00-008 (Governance):** Foundation Audit & Approval — independent audit across all 13 governance domains (`13/13 PASS`, `GO`; synced at `82bc3edd108748f37904d9e4ba318fdcdfd67b44`).
- **P00-008R1 (Governance):** GitHub Audit Artifact Reconciliation — `3/3 VERIFIED` on `GitHub/main` (`1aa21f947cb1d41f3837d562579c5725cc3855d5`).
- **P00-008R2 (Governance):** Governance Closure & State Reconciliation — owner-approved closure of `P00-008` (`COMPLETE & APPROVED`), unlock of `P01-001`, and `SYNCED & VERIFIED ON GITHUB/MAIN` (`e997620c72bf17d4589ebf7a149f07f16a0b55d6`).
- **P00-008R3 (Governance):** Post-Sync State Reconciliation — reconciled current-state documents against `e997620c72bf17d4589ebf7a149f07f16a0b55d6` while preserving `P00-008R2` historical artifacts.

---

## Phase P01 — Project and Storage Foundation *(Core + Infra Workstream Only)*
Prerequisite: `P00-008` `COMPLETE & APPROVED` *(Satisfied via `P00-008R2`, `SYNCED & VERIFIED`; separate explicit owner authorization required to start `P01-001`)*.

1. **P01-001 — Repository & Module Foundation (Core + Config) [`COMPLETE` — `P01-001` (`737d6ed`), `P01-001R2` (`7bedb18`), `P01-001R3` (`d843568`), & `P01-001R3-FINAL` (`584ca0f`) `SYNCED & VERIFIED ON GITHUB/MAIN`; `CONF-004` `DEFERRED`]:**
   - Reconcile Android Gradle project (`FinPilot` naming, unique `applicationId`, and owner-approved cleanup of excluded Firebase/AI dependencies and `.env.example` `GEMINI_API_KEY` noise; `FIND-003` / `CONF-001`–`CONF-004`).
   - Establish strict 4-layer package/module structure (`domain`, `application`, `infrastructure`, `presentation`) enforcing dependency rules (`ADR-013`–`ADR-018`) and patch/manifest export workflow (`FIND-002`).
2. **P01-002 — Domain & Application Contracts (Core) [`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN` at `8b6b3d4` / `567d15f`]:**
   - Define initial Domain base types (`SpaceId`, `AccountId`, `CategoryId`, `TransactionId`, `CurrencyCode` default `VND`), Application API / UI Contract interfaces, Input/Output DTOs, and Result/Error sealed models.
3. **P01-003 — Repository Interfaces & Space Isolation Guard (Core) [`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN` at `f0acb3e` / `3fcec5b`]:**
   - Define `SpaceRepository`, `ManifestRepository`, `BackupRepository`, `LocalCachePort` (optional non-authoritative local cache port; no concrete Room/DataStore technology selected), `AuthGateway`, and pure `SpaceIsolationGuard` / `PortSpaceGuard` enforcing explicit `SpaceId` scoping.
4. **P01-004 — Google Identity Services & Drive OAuth Separation (Infra + Composition Root) [`IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`; `SYNCED & VERIFIED ON GITHUB/MAIN` at `772f3319`]:**
   - Implemented Google Sign-In via Credential Manager (`googleid`) with `nimbus-jose-jwt` RS256/JWKS (`https://www.googleapis.com/oauth2/v3/certs`) cryptographic ID token verification (`P01-004R2`) and separate Drive OAuth request (`https://www.googleapis.com/auth/drive.appdata`) via `AuthorizationClient`.
   - Implemented mandatory signed-in account vs Drive-authorized account verification guard (`about.get` HTTPS-pinned verified email comparison; blocks Drive I/O & cache writes on mismatch/unverified; truthful `signOut()` error handling) and wired `AuthGateway` -> `SessionAuthApplicationService` -> `SessionSyncContract` via `ADR-019` `:app` composition root (`FinPilotCompositionRoot` + `ActivityAuthHost`, `55/55` tests PASS reported in `P01-004-FINAL-TEST-REPORT.md`; external Google Cloud OAuth & real-device Play Services verification open under `FIND-EXT-001`).
5. **P01-005 — AppDataFolder Client, Manifest & Per-Space Files (Infra) [`IMPLEMENTED — PENDING LIVE INTEGRATION VERIFICATION`; `SYNCED & VERIFIED ON GITHUB/MAIN` at `772f3319`]:**
   - Implemented Drive API v3 `AppDataFolder` client (`OkHttpDriveAppDataClient`), fail-closed `DriveAuthorizedSessionGate`, `AppDataJsonCodec` (`finpilot.manifest.v1` / `finpilot.space.v1`, `schemaVersion = 1`), `DriveErrorMapper`, `DriveManifestRepository`, and `DriveSpaceRepository` (`66/66` mocked/unit tests reported PASS in `P01-005-TEST-REPORT.md`, NOT rerun in `P01-005R1`; real Google Drive API v3 CRUD/E2E pending `FIND-EXT-001`).
   - Preserves fail-closed duplicate-file rejection (`ConflictReason.INVALID_STATE_TRANSITION`); does not implement `ADR-008` sequential write-queue, backoff retry, or `clientOperationId` idempotency (assigned to `P01-006`).
6. **P01-006 — Serialized Write Queue, Conflict Detection & Idempotent Retry (Infra/App) [`NOT STARTED / LOCKED`]:**
   - Implement per-resource FIFO serialized write queue.
   - Implement optimistic conflict detection (`version`/`headRevisionId`/`md5Checksum`/`modifiedTime`), `clientOperationId` deduplication, and transient-only backoff retry.
   - Implement backup/restore repository contract design and optional Android non-authoritative local cache interface (`Room` or `DataStore` technical evaluation only, not pre-approved).
7. **P01-007 — P01 Core Verification Suite (Core QA):**
   - Unit and contract tests for package dependency isolation, schema serialization/versioning, Space isolation, account-match rejection, write-queue serialization, and conflict detection.

---

## Phase P02 — Financial Core *(Core Workstream — Independent of UI)*
Prerequisite: `P01` COMPLETE.

1. **P02-001 — Money Model & Integer Arithmetic (Domain):**
   - Safe 64-bit integer `Money` type, overflow guards, `VND` default, zero floating-point math.
2. **P02-002 — Space & Category Domain Rules (Domain):**
   - Space lifecycle (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`), single currency per Space, Category kinds (`INCOME`, `EXPENSE`), Space isolation invariants.
3. **P02-003 — Transaction Lifecycle & Immutability (Domain):**
   - `INCOME`, `EXPENSE`, `TRANSFER` entities; `DRAFT`, `CONFIRMED`, `VOIDED` state machine; void/reversal rules prohibiting physical deletion of confirmed records.
4. **P02-004 — Balance & Cash Flow Engine (Domain):**
   - Authoritative calculation: `Balance = Opening Balance + Confirmed Income - Confirmed Expense + Transfer In - Transfer Out`; opening balance excluded from income.
5. **P02-005 — Financial Core Application Use Cases & Tests (Application + Core QA):**
   - Create/update/confirm/void transaction use cases, Space & Category use cases, history filtering queries, and comprehensive pure JVM Domain/Application test suite.

---

## Phase P03 — Accounts and Transfers *(Core Workstream — Independent of UI)*
Prerequisite: `P02` COMPLETE.

1. **P03-001 — Account Domain & Opening Balance Rules (Domain + App):**
   - Account creation, editing metadata, archiving, and opening balance invariants (not counted as income).
2. **P03-002 — Same-Space Transfer Rules (Domain + App):**
   - Enforce `fromAccount.spaceId == toAccount.spaceId == tx.spaceId`, `fromAccountId != toAccountId`, positive integer amount, and non-income/non-expense reporting neutrality.
3. **P03-003 — Space-Scoped Reporting & Filter Engine (Domain + App):**
   - Per-Space summary DTOs, cash flow totals, account breakdown, category breakdown, multi-criteria transaction filter engine.
4. **P03-004 — P03 Core Verification Suite (Core QA):**
   - Extensive unit tests for multi-account balances, same-Space transfer invariants, cross-Space rejection, voided transfer reversal, and report scoping.

---

## Phase P04 — UI Foundation and Transaction UX *(UI Workstream via Application API)*
Prerequisite: `P03` COMPLETE.

1. **P04-001 — Design System, Navigation & Auth/Drive Gate UI (Presentation):**
   - Material 3 theme, adaptive layout shell, Google Sign-In screen, separate Drive `drive.appdata` authorization flow, account-mismatch & sync-conflict banners via Application API.
2. **P04-002 — Multi-Space Switcher & Space Management UI (Presentation):**
   - Space selector (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`), Space creation/rename UI calling Application Use Cases.
3. **P04-003 — Accounts & Categories UI (Presentation):**
   - Account list (displaying Application-provided balances only), create account with opening balance, category management UI.
4. **P04-004 — Transaction Entry, Transfer & History Filter UI (Presentation):**
   - Income/Expense/Transfer forms, Draft/Confirm/Void actions, transaction history list with filters — zero Domain math or Drive calls in UI.

---

## Phase P05 — Dashboard and Reports *(UI Workstream via Application API)*
Prerequisite: `P04` COMPLETE.

1. **P05-001 — Active Space Dashboard UI (Presentation):**
   - Balance overview, period Confirmed Income / Expense / Net Cash Flow cards, recent transactions fed strictly by Application Output DTOs.
2. **P05-002 — Financial Reports & Charts UI (Presentation):**
   - Space-scoped category breakdown, account balance distribution, and cash flow trend charts rendered from Application report DTOs.
3. **P05-003 — Presentation Decoupling & UI Test Pass (UI QA):**
   - UI tests with fake Application API verifying zero Drive imports and zero independent balance calculations in Presentation.

---

## Phase P06 — Data Security, Backup and Recovery *(Core + Infra + UI)*
Prerequisite: `P05` COMPLETE.

1. **P06-001 — In-Drive AppDataFolder Backup & Restore (Core + Infra):**
   - Manual & automatic (`PRE_RESTORE`, `PRE_MIGRATION`, `CONFLICT_SAFETY`) backup creation, bounded retention, and validated restore flow.
2. **P06-002 — External Export & Import Independent of AppDataFolder (Core + Infra):**
   - Portable JSON export (`finpilot.export.v1`) via Android SAF (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`), checksum & Domain invariant validation, Restore Existing vs Import as New Space.
3. **P06-003 — Backup, Export, Import & Conflict Resolution UI (Presentation):**
   - Backup manager screen, external export/import flows, AppDataFolder deletion risk notice, and SyncConflict resolution UX via Application API.
4. **P06-004 — Resilience & Corruption Recovery Tests (Core + Infra QA):**
   - Tests for corrupted import rejection, schema version rejection, pre-restore snapshot creation, cache purge on switch/restore, and duplicate prevention.

---

## Phase P07 — Regression, Audit and Release *(QA & Governance)*
Prerequisite: `P06` COMPLETE.

1. **P07-001 — End-to-End Regression & Integration Suite (QA):**
   - Full Core, Infra, and Presentation test suite execution with recorded logs.
2. **P07-002 — Final Architecture & Financial Invariant Audit (Governance):**
   - Verify `ADR-013`–`ADR-017`, Space Isolation, zero excluded backend/AI artifacts, and Play Policy compliance.
3. **P07-003 — Release Readiness & Sign-Off (Governance):**
   - Release build verification, `MASTER_STATE.md` / `EVIDENCE_INDEX.md` finalization, release checklist sign-off.
