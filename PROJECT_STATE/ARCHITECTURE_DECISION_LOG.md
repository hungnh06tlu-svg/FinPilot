# ARCHITECTURE DECISION LOG — FinPilot

**Document ID:** P00-ADR-LOG  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Reconciled from P00-DOC-002 & P00-008)  
**Last Updated:** 2026-12-14  

> **Verification Note:** `ADR-001` through `ADR-017` were consolidated in `P00-DOC-001` and exist on canonical `GitHub/main` (`https://github.com/hungnh06tlu-svg/FinPilot`, commit `1f47da5ae437115b35c22d79b2bf19d4c67cfcbd`). Historical content of approved ADRs `ADR-001`–`ADR-017` is preserved verbatim below. `ADR-018` (`P00-DOC-002`) has been synchronized and verified on `GitHub/main` at commit `8381cfe0469ca6e8743e425e49ed04d58a77e293` (confirmed alongside `P00-008` at `82bc3edd108748f37904d9e4ba318fdcdfd67b44` and `P00-008R1` at `1aa21f947cb1d41f3837d562579c5725cc3855d5`). Under `P00-008R2`, `P00-008` is closed as `COMPLETE & APPROVED`.

---

## Summary Index

| ID | Title | Status |
| :--- | :--- | :--- |
| ADR-001 | Single-Owner Multi-Space Ledger Model | Accepted (Baseline — Preserved) |
| ADR-002 | Safe Integer Money Arithmetic & Default VND | Accepted (Baseline — Preserved) |
| ADR-003 | Immutable Financial History (Void/Reversal) | Accepted (Baseline — Preserved) |
| ADR-004 | Google Identity Services Auth & Separate Drive Scope | Accepted (Baseline — Preserved) |
| ADR-005 | Google Drive AppDataFolder as Primary Storage | Accepted (Baseline — Preserved) |
| ADR-006 | Strict Exclusion of Firebase, Cloud SQL & Backend Servers | Accepted (Baseline — Preserved) |
| ADR-007 | Manifest + Per-Space File Partitioning & Schema Versioning | Accepted (Baseline — Preserved) |
| ADR-008 | Serialized Writes, Optimistic Conflict Detection & Idempotency | Accepted (Baseline — Preserved) |
| ADR-009 | Optional Non-Authoritative Local Cache Only *(Cache tech reconciled in ADR-018)* | Accepted (Baseline — Preserved) |
| ADR-010 | Independent Export/Import Outside AppDataFolder | Accepted (Baseline — Preserved) |
| ADR-011 | Same-Space Transfer Neutrality | Accepted (Baseline — Preserved) |
| ADR-012 | MVP Exclusion of AI Advisory, FX, Bank Sync & Multi-User | Accepted (Baseline — Preserved) |
| **ADR-013** | **Presentation Layer is independent of Domain Core** | **Accepted (Mandatory — Preserved)** |
| **ADR-014** | **UI communicates through Application API / UI Contract** | **Accepted (Mandatory — Preserved)** |
| **ADR-015** | **UI cannot directly access Google Drive API** | **Accepted (Mandatory — Preserved)** |
| **ADR-016** | **UI can be replaced without changing Financial Rules or Data Schema** | **Accepted (Mandatory — Preserved)** |
| **ADR-017** | **Domain cannot depend on UI frameworks or storage providers** | **Accepted (Mandatory — Preserved)** |
| **ADR-018** | **Canonical FinPilot Identity, Android Kotlin + Jetpack Compose Platform & Android Non-Authoritative Cache** | **Accepted (Owner-Approved — Verified on `GitHub/main` `8381cfe`)** |
| **ADR-019** | **Narrow Composition Root Dependency (`:app` -> `:infrastructure`)** | **Accepted (Owner-Approved — `P01-004` Finalization; `SYNCED & VERIFIED ON GITHUB/MAIN` at `772f331`)** |

---

## Foundational Product, Storage & Financial Decisions (ADR-001 to ADR-012 — Historical Record Preserved)

### ADR-001: Single-Owner Multi-Space Ledger Model
- **Context:** Users need to separate personal, family, business, and special-purpose finances without maintaining separate accounts or risking cross-contamination.
- **Decision:** Model four Space types (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`) owned by a single Google account, where every financial record belongs to exactly one `spaceId`.
- **Rationale:** Guarantees clean reporting, isolated balances, and zero multi-tenant permission complexity in MVP.
- **Consequences:** All queries, transfers, categories, and reports must enforce `spaceId` scoping.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-002: Safe Integer Money Arithmetic & Default VND
- **Context:** Floating-point arithmetic (`Double`/`Float`) introduces binary rounding drift in financial sums and balances.
- **Decision:** Represent all monetary values as safe 64-bit integers (`Long`), default currency `VND`, with one currency per Space in MVP.
- **Rationale:** Eliminates floating-point precision errors and matches `VND` integer denomination naturally.
- **Consequences:** Domain `Money` type must reject floating-point arithmetic; overflow checks are required on sums.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-003: Immutable Financial History (Void/Reversal)
- **Context:** Physical deletion of confirmed transactions breaks auditability and can desynchronize historical cash-flow reports.
- **Decision:** Use transaction statuses `DRAFT`, `CONFIRMED`, and `VOIDED`; only `CONFIRMED` transactions affect balances, and confirmed records are voided/reversed rather than physically deleted.
- **Rationale:** Preserves an auditable ledger trail while keeping balance calculation deterministic.
- **Consequences:** UI must expose void/reversal workflows for confirmed records instead of destructive delete.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-004: Google Identity Services Auth & Separate Drive Scope
- **Context:** The app requires user sign-in and Drive access without Firebase Authentication or a backend token server.
- **Decision:** Use Google Identity Services with separate Sign-In and Drive authorization (`https://www.googleapis.com/auth/drive.appdata`), and verify account equality before any Drive I/O.
- **Rationale:** Follows least-privilege progressive authorization and prevents reading/writing to the wrong Google account's AppDataFolder.
- **Consequences:** Infrastructure must implement an explicit account-matching guard and re-authorization flow on mismatch.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-005: Google Drive AppDataFolder as Primary Storage
- **Context:** MVP requires cloud persistence owned by the user at zero backend infrastructure cost.
- **Decision:** Store primary financial data in the user's Google Drive `AppDataFolder` via Google Drive API.
- **Rationale:** Zero server cost, user-owned storage quota, hidden from casual clutter in My Drive.
- **Consequences:** Drive is file storage (not SQL); serialized writes, conflict detection, and external export are mandatory.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-006: Strict Exclusion of Firebase, Cloud SQL & Backend Servers
- **Context:** Starter templates in AI Studio often include Firebase/Firestore/AI Logic defaults.
- **Decision:** Strictly exclude Cloud SQL, Firestore, Firebase Auth, Firebase RTDB, permanent backend servers, and unapproved paid infrastructure from MVP.
- **Rationale:** Enforces zero-backend cost governance and single-source-of-truth in Google Drive `AppDataFolder`.
- **Consequences:** Existing Firebase dependencies in the template `app/build.gradle.kts` must be removed/disabled in `P01`.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-007: Manifest + Per-Space File Partitioning & Schema Versioning
- **Context:** Storing all Spaces in one monolithic JSON file increases write contention, payload size, and corruption blast radius.
- **Decision:** Use one `manifest.json` index plus one primary data file per Space (`space_<spaceId>.json`) and dedicated backup files, all carrying explicit `schemaVersion`.
- **Rationale:** Limits routine reads/writes to the active Space and enables safe forward schema migrations.
- **Consequences:** Multi-file updates (e.g., Space creation updating manifest + Space file) cannot be atomic on Drive and require reconciliation logic.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-008: Serialized Writes, Optimistic Conflict Detection & Idempotency
- **Context:** Google Drive does not provide SQL transactions, strong compare-and-swap across files, or atomic multi-file commits.
- **Decision:** Serialize all Drive writes through a sequential per-Space/manifest write queue, attach revision/ETag/modifiedTime checks for conflict detection, and use idempotent operation IDs for safe retries.
- **Rationale:** Prevents race conditions, lost updates, and duplicate transaction creation on retry.
- **Consequences:** Concurrent edits from multiple devices require explicit user-visible conflict detection and recovery.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-009: Optional Non-Authoritative Local Cache Only
- **Context:** Offline responsiveness and faster startup may benefit from local caching (referred to as IndexedDB in web contexts or local DB/file cache on Android).
- **Decision:** Allow an optional local cache strictly inside Infrastructure as a non-authoritative read/staging cache; Google Drive `AppDataFolder` remains the primary source of truth.
- **Rationale:** Prevents split-brain truth and ensures UI/Domain never treat local cache as canonical over verified Space files.
- **Consequences:** Cache can be cleared and rebuilt from Drive at any time.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-010: Independent Export/Import Outside AppDataFolder
- **Context:** Google Drive `AppDataFolder` is hidden and can be permanently wiped by the user disconnecting the app or clearing hidden app data in Drive settings.
- **Decision:** Provide user-initiated export and import of Space bundles outside `AppDataFolder` (local device/user-selected location).
- **Rationale:** Protects users against irreversible `AppDataFolder` deletion and guarantees data portability.
- **Consequences:** Export format must be self-describing (`schemaVersion`, checksums) and validated against Domain rules on import.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-011: Same-Space Transfer Neutrality
- **Context:** Moving money between accounts in the same Space must not inflate income or expense reports.
- **Decision:** Restrict `TRANSFER` strictly to two accounts within the same Space and exclude transfers from income and expense totals.
- **Rationale:** Preserves true cash flow and net-worth consistency within each Space.
- **Consequences:** Balance formula explicitly adds `+ Transfer In - Transfer Out` per account while keeping Space-level net cash flow equal to `Confirmed Income - Confirmed Expense`.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

### ADR-012: MVP Exclusion of AI Advisory, FX, Bank Sync & Multi-User
- **Context:** Scope creep into AI advisory, FX, bank APIs, or multi-user sharing compromises MVP delivery, cost governance, and Drive file model simplicity.
- **Decision:** Exclude all five capabilities from MVP; reject any AI/Gemini additions during P01–P07 MVP.
- **Rationale:** Keeps MVP focused, deterministic, auditable, and zero-cost.
- **Consequences:** Template `.env.example` / Firebase AI references are out-of-scope artifacts to be cleaned up in `P01`.
- **Status:** Accepted (Baseline — Local; not verified on GitHub/main).

---

## Mandatory UI Independence Decisions (ADR-013 to ADR-017 — Historical Record Preserved)

### ADR-013: Presentation Layer is independent of Domain Core
- **Context:** UI frameworks, layouts, and state containers evolve frequently (e.g., Compose redesigns, navigation refactors, multi-platform UI shells). Tightly coupling UI components to Domain entities (`Money`, `Transaction`, `Account` internals) causes UI changes to ripple into financial logic and risks accidental rule bypasses.
- **Decision:** The Presentation Layer MUST remain completely independent of Domain Core implementation types and internals; Presentation has no compile-time or runtime dependency on Domain Core business logic.
- **Rationale:** Isolates financial truth from visual presentation, allows parallel UI and Core development (`P02`/`P03` vs `P04`/`P05`), and ensures UI refactors cannot break financial invariants.
- **Consequences:** Presentation only consumes immutable presentation/output DTOs and submits input commands defined at the Application boundary; additional DTO mapping code is required in Application.
- **Status:** Accepted (Mandatory — Local; not verified on GitHub/main).

### ADR-014: UI communicates through Application API / UI Contract
- **Context:** Without a single explicit boundary, screens and ViewModels tend to query repositories directly, mix validation rules into forms, or assemble ad-hoc Domain calls.
- **Decision:** All interactions between Presentation and the rest of the system MUST pass exclusively through a stable **Application API / UI Contract** (Use Cases, Application Services, Input DTOs, Output DTOs, and structured Result/Error contracts).
- **Rationale:** Establishes a single, versionable, testable contract for Space switching, transaction lifecycle (`DRAFT`/`CONFIRMED`/`VOIDED`), reporting, and backup/restore orchestration.
- **Consequences:** Every user action maps to an Application Use Case; UI forms perform only ergonomic input formatting while Application/Domain enforce authoritative validation.
- **Status:** Accepted (Mandatory — Local; not verified on GitHub/main).

### ADR-015: UI cannot directly access Google Drive API
- **Context:** Direct Drive API calls from UI screens or ViewModels bypass serialized write queues, conflict detection, account-match checks, and Space isolation guards, leading to race conditions and corrupted `AppDataFolder` files.
- **Decision:** Presentation/UI code is strictly forbidden from importing, invoking, or holding references to Google Drive API clients, Drive file IDs, or `AppDataFolder` transport details.
- **Rationale:** Centralizes Drive OAuth verification, write serialization, retry/idempotency, and error handling inside Infrastructure orchestrated by Application.
- **Consequences:** UI interacts with sync/backup status solely via Application status DTOs and triggers sync/backup/export actions via Application Use Cases; Drive auth prompts are coordinated through an Infrastructure/Application auth port.
- **Status:** Accepted (Mandatory — Local; not verified on GitHub/main).

### ADR-016: UI can be replaced without changing Financial Rules or Data Schema
- **Context:** Product evolution often requires overhauling visual design, screen flows, or even replacing the UI toolkit entirely. If UI assumptions leak into JSON schemas or balance logic, a UI rewrite forces dangerous data migrations.
- **Decision:** FINAPP's persisted JSON schema (`manifest.json`, `space_<id>.json`, backup files) and Financial Rules MUST contain zero UI-specific concepts (no widget state, route names, color tokens, or display strings), guaranteeing the entire Presentation layer can be replaced without altering Financial Rules or the Data Schema.
- **Rationale:** Protects long-term user financial records in Google Drive `AppDataFolder` from UI churn and preserves backward compatibility across UI generations.
- **Consequences:** Formatting (currency display strings, localized labels, chart series geometry) happens in Presentation/UI mappers from clean numeric/enum DTOs, never persisted in Drive files or Domain Core.
- **Status:** Accepted (Mandatory — Local; not verified on GitHub/main).

### ADR-017: Domain cannot depend on UI frameworks or storage providers
- **Context:** If Domain entities or balance calculators import Android UI/Compose classes, Google Play Services, Drive REST models, Room annotations, or IndexedDB APIs, Domain Core becomes untestable in isolation and locked to a single vendor/framework.
- **Decision:** Domain Core MUST be pure language code with zero dependencies on UI frameworks, Android/browser runtime APIs, Google Identity/Drive SDKs, or any persistence/cache provider.
- **Rationale:** Guarantees portable, deterministic, millisecond-fast unit testing of all financial invariants (`P02`, `P03`) and strict adherence to Clean Architecture dependency inversion.
- **Consequences:** Domain Core defines pure models and pure functions/services (plus abstract port interfaces if needed); all serialization annotations, Drive DTOs, and platform hooks live strictly in Infrastructure.
- **Status:** Accepted (Mandatory — Local; not verified on GitHub/main).

---

## Platform & Canonical Identity Decisions (ADR-018)

### ADR-018: Canonical FinPilot Identity, Android Kotlin + Jetpack Compose Platform & Android Non-Authoritative Cache
- **Context:** Following `GOV-REPO-002` reconciliation against `https://github.com/hungnh06tlu-svg/FinPilot` (`main`, commit `1f47da5ae437115b35c22d79b2bf19d4c67cfcbd`), two inconsistencies existed in `P00-DOC-001`: (1) foundation documents used legacy product/schema naming (`FINAPP` / `finapp.*.v1`), and (2) cache guidance referenced Web `IndexedDB` while the approved runtime is Android in Google AI Studio.
- **Decision:**
  1. **Canonical Identity & Repository:** The sole official product name is **FinPilot**; the sole canonical GitHub repository is `hungnh06tlu-svg/FinPilot` (`main`). Legacy `FINAPP` naming is retired across all active documentation and superseded by `FinPilot` (and schema prefixes `finpilot.manifest.v1`, `finpilot.space.v1`, `finpilot.backup.v1`, `finpilot.export.v1`), while preserving historical text of `ADR-001`–`ADR-017`.
  2. **Development & Output Platform:** **Google AI Studio** is the development environment; the output product is an **Android application** implemented in **Kotlin + Jetpack Compose**.
  3. **Architectural & UI Independence Continuity:** Presentation (Jetpack Compose) communicates strictly through Application API / UI Contract (`ADR-014`), never directly accesses Google Drive API (`ADR-015`), and never independently computes authoritative financial balances (`ADR-013`). Domain Core remains pure Kotlin with zero dependencies on UI frameworks, Android framework (`android.*`), Google APIs, or storage providers (`ADR-017`).
  4. **Storage & Cache Alignment:** Google Drive `AppDataFolder` remains the sole cloud source of truth. Web `IndexedDB` is removed as an Android cache technology and replaced with **Android non-authoritative local cache** inside Infrastructure. `Room` or `DataStore` are designated only as technical options for evaluation in `P01`, not automatically approved.
- **Rationale:** Aligns governance, schema identifiers, platform architecture, and Android implementation planning with explicit owner decisions without weakening UI independence, Space Isolation, or Financial Truth.
- **Consequences:** All `P00` foundation documents standardize on `FinPilot` and `finpilot.*.v1`; `P01-001` template alignment and cache evaluation remain gated behind `P00-008` approval (`COMPLETE & APPROVED` via `P00-008R2`); subsequent `P01+` tasks continue using verified patch/manifest exports because the AI Studio container has no `.git` or push credentials (`FIND-002`).
- **Status:** Accepted (Owner-Approved via `P00-DOC-002`; synced and verified on `GitHub/main` at commit `8381cfe0469ca6e8743e425e49ed04d58a77e293`; `P00-008` closed & approved under `P00-008R2`).

---

## Composition Root & Dependency Wiring Decision (ADR-019)

### ADR-019: Narrow Composition Root Dependency (`:app` -> `:infrastructure`)
- **Context:** Following `P01-004` and `P01-004R2`, `:infrastructure` contains `GoogleAuthGateway` and Android/Play Services adapters (`AndroidCredentialManagerAdapter`, `PlayServicesDriveAuthorizationAdapter`, `OkHttpGoogleJwksProvider`, `GoogleIdTokenValidator`, `OkHttpDriveAboutApiClient`, `AccountMatchGuard`) implementing `:application` port `AuthGateway`. Meanwhile, `app/build.gradle.kts` depended exclusively on `:application` (`ADR-013`–`ADR-015`), preventing `:app` from instantiating and binding Infrastructure implementations to Application ports at runtime (`FIND-ARCH-001`).
- **Decision:**
  1. `:app` **MAY** depend on `:infrastructure` **exclusively at the application composition root** (`com.hungnh06tlu.finpilot.composition`) using explicit dependency construction/injection to instantiate Infrastructure implementations and connect them to Application ports (`AuthGateway`).
  2. Presentation/UI code (Compose screens, ViewModels, and `MainActivity` UI outside `com.hungnh06tlu.finpilot.composition`) **MUST** continue calling Application APIs (`SessionSyncContract` / `FinPilotApplicationApi`) exclusively and **MUST NEVER** import `:domain`, `:infrastructure`, `:application.port`, Drive API clients, or OAuth tokens.
  3. Global mutable service locators and hidden dependency containers are prohibited; composition uses explicit construction scoped to the Android lifecycle host (`ComponentActivity`).
  4. `:domain` remains pure JVM Kotlin with zero Android/UI/Google/storage dependencies (`ADR-017`); `:application` **MUST NOT** depend on `:infrastructure` (`ADR-014`); `:infrastructure` implements existing Application ports (`ADR-015`).
- **Rationale:** Enables concrete runtime wiring between Application ports and Infrastructure adapters in Android while preserving UI independence, security isolation, and automated layer-boundary verification (`ArchitectureBoundaryTest` and `RepositoryPortsAndIsolationTest`).
- **Consequences:** `app/build.gradle.kts` adds `implementation(project(":infrastructure"))` strictly scoped to `com.hungnh06tlu.finpilot.composition`; automated boundary tests explicitly enforce that all non-composition `:app` sources remain isolated from `:domain`, `:infrastructure`, and `:application.port`; all `P01-004R2` RS256/JWKS and `AccountMatchGuard` protections remain untouched. External Google Cloud OAuth Client ID registration and real-device Play Services verification remain open (`P01-005`–`P01-007` remain `NOT STARTED / LOCKED`).
- **Status:** Accepted (Owner-Approved — `P01-004` Finalization; `SYNCED & VERIFIED ON GITHUB/MAIN` at commit `772f331904a918718fc49867554d327a103c4095`, parent `8501c16e25125b19438bf70581ed8f78ab8d2114`; earlier `PATCH GENERATED — SYNC PENDING` text represents historical pre-sync status reconciled in `P01-005R1`; external Google Cloud OAuth & live device verification remain pending under `FIND-EXT-001`).
