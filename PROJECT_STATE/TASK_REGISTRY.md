# TASK REGISTRY — FinPilot

**Document ID:** P00-TASKS  
**Phase:** P01 — Project and Storage Foundation  
**Task:** P01-004 (`IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION`; synced at `772f331`), P01-005 (`IMPLEMENTED — PENDING LIVE INTEGRATION VERIFICATION`; synced at `772f331`), `P01-005R1` (`PATCH GENERATED — SYNC PENDING` beyond `772f331`); `P01-006`–`P01-007` (`NOT STARTED / LOCKED`)  
**Last Updated:** 2026-12-17  

---

## Status Legend
- `COMPLETE` — Delivered and verified with recorded evidence.
- `COMPLETE & APPROVED` — Delivered, verified, and formally approved by the project owner.
- `READY / UNLOCKED` — Prerequisite gate passed and authorized; awaiting execution start.
- `IN PROGRESS` — Currently active.
- `NOT STARTED` — Planned/prepared, awaiting execution or prerequisite gate.
- `BLOCKED` — Halted pending dependency or resolution.
- `PARTIAL` — Partially completed with remaining gaps.

---

## P00 — Foundation *(Phase `COMPLETE`)*

| Task ID | Title | Workstream | Dependencies | Status | Evidence Ref |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `P00-DOC-001` | Foundation Documentation Consolidation | Governance | Workspace inspection | `COMPLETE` | `EVID-P00-DOC-001` |
| `GOV-REPO-002` | Canonical Repository Reconciliation (Read-Only Audit) | Governance | `P00-DOC-001` | `COMPLETE` | `EVID-GOV-REPO-002` |
| `P00-DOC-002` | Canonical Identity & Platform Reconciliation | Governance | `GOV-REPO-002` | `COMPLETE` | `EVID-P00-DOC-002` |
| `P00-008` | Foundation Audit & Approval | Governance | `P00-DOC-002` + GitHub sync | `COMPLETE & APPROVED` | `EVID-P00-008` |
| `P00-008R1` | GitHub Audit Artifact Reconciliation | Governance | `P00-008` GitHub sync | `COMPLETE` (`3/3 VERIFIED`) | `EVID-P00-008R1` |
| `P00-008R2` | Governance Closure & State Reconciliation | Governance | Owner approval + `P00-008R1` | `COMPLETE` *(SYNCED & VERIFIED at `e997620`)* | `EVID-P00-008R2` |
| `P00-008R3` | Post-Sync State Reconciliation | Governance | `P00-008R2` GitHub sync (`e997620`) | `COMPLETE` *(SYNCED & VERIFIED at `95a30a5`)* | `EVID-P00-008R3` |

---

## P01 — Project and Storage Foundation *(Core + Infra)*

| Task ID | Title | Workstream | Dependencies | Status |
| :--- | :--- | :--- | :--- | :--- |
| `P01-001` | Repository & 4-Layer Module Foundation (Template Cleanup) | Core + Config | `P00-008` (`COMPLETE & APPROVED`) + explicit owner authorization | `COMPLETE` *(`P01-001` [`737d6ed`], `P01-001R2` [`7bedb18`], `P01-001R3` [`d843568`], & `P01-001R3-FINAL` [`584ca0f`] `COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`; `CONF-004` `DEFERRED`; refs `EVID-P01-001`, `EVID-P01-001R2`, `EVID-P01-001R3`, `EVID-P01-001R3-FINAL`)* |
| `P01-002` | Domain & Application Contracts (UI Contract & DTOs) | Core | `P01-001` + explicit owner authorization | `COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN` *(commit `8b6b3d4` + closeout `567d15f`; `21/21` tests PASS reported in `EVID-P01-002`; ref `EVID-P01-002`, `EVID-P01-002-FINAL-SYNC`)* |
| `P01-003` | Repository Interfaces & Space Isolation Guard | Core | `P01-002` + explicit owner authorization | `COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN` *(commit `f0acb3e`; `29/29` tests PASS as reported by AI Studio; ref `EVID-P01-003` + `EVID-P01-003-FINAL-SYNC`)* |
| `P01-004` | Google Identity Services & Separate Drive OAuth | Infra + Composition Root | `P01-003` | `IMPLEMENTED — PENDING LIVE OAUTH/DEVICE VERIFICATION` *(`P01-004` [`381eb0c`], `P01-004R1` [`161885e9`], `P01-004R2` [`4a372cce`], `8501c16`, and `P01-004 FINALIZATION` [`772f3319`, adding `ADR-019`, `SessionAuthApplicationService`, & `:app` `FinPilotCompositionRoot`] **`SYNCED & VERIFIED ON GITHUB/MAIN`**; `55/55` tests & `compile_applet`/`assembleDebug` PASS reported in `EVID-P01-004-FINAL`, NOT rerun in `P01-005R1`; NOT `COMPLETE` while `FIND-EXT-001` external OAuth/device E2E remains open; refs `EVID-P01-004`..`EVID-P01-004-FINAL`, `EVID-P01-005R1`)* |
| `P01-005` | AppDataFolder Client, Manifest & Per-Space Files + Versioning | Infra | `P01-004` *(independently authorized by Owner)* | `IMPLEMENTED — PENDING LIVE INTEGRATION VERIFICATION` *(`OkHttpDriveAppDataClient`, `DriveAuthorizedSessionGate`, `AppDataJsonCodec`, `DriveErrorMapper`, `DriveManifestRepository`, `DriveSpaceRepository`, tests, reports, `P01-005.patch`, & `P01-005-SHA256-MANIFEST.txt` **`SYNCED & VERIFIED ON GITHUB/MAIN`** at `772f3319` with `39/39` manifest entries verified; `66/66` mocked/unit tests reported PASS in `P01-005-TEST-REPORT.md`, NOT rerun in `P01-005R1`; real Google Drive API v3 CRUD/E2E pending `FIND-EXT-001`; `ADR-008` queue/retry/idempotency assigned to `P01-006` & fail-closed duplicate guard preserved; refs `EVID-P01-005`, `EVID-P01-005R1`)* |
| `P01-006` | Serialized Write Queue, Conflict Detection, Retry & Backup Design | Infra + App | `P01-005` | `NOT STARTED` *(LOCKED)* |
| `P01-007` | P01 Core & Storage Verification Suite | Core QA | `P01-006` | `NOT STARTED` |

---

## P02 — Financial Core *(Core — UI Independent)*

| Task ID | Title | Workstream | Dependencies | Status |
| :--- | :--- | :--- | :--- | :--- |
| `P02-001` | Safe Integer Money Model & VND Rules | Core (Domain) | `P01-007` | `NOT STARTED` |
| `P02-002` | Space & Category Domain Rules | Core (Domain) | `P02-001` | `NOT STARTED` |
| `P02-003` | Transaction Lifecycle (`DRAFT`/`CONFIRMED`/`VOIDED`) & Immutability | Core (Domain) | `P02-002` | `NOT STARTED` |
| `P02-004` | Authoritative Balance & Cash Flow Calculation Engine | Core (Domain) | `P02-003` | `NOT STARTED` |
| `P02-005` | Financial Core Application Use Cases & Unit Test Suite | Core (App + QA) | `P02-004` | `NOT STARTED` |

---

## P03 — Accounts and Transfers *(Core — UI Independent)*

| Task ID | Title | Workstream | Dependencies | Status |
| :--- | :--- | :--- | :--- | :--- |
| `P03-001` | Account Rules & Opening Balance Non-Income Invariant | Core (Domain + App) | `P02-005` | `NOT STARTED` |
| `P03-002` | Same-Space Transfer Rules & Neutrality Invariant | Core (Domain + App) | `P03-001` | `NOT STARTED` |
| `P03-003` | Space-Scoped Reporting & Transaction Filter Services | Core (Domain + App) | `P03-002` | `NOT STARTED` |
| `P03-004` | P03 Core Verification Suite | Core QA | `P03-003` | `NOT STARTED` |

---

## P04 — UI Foundation and Transaction UX *(UI via Application API)*

| Task ID | Title | Workstream | Dependencies | Status |
| :--- | :--- | :--- | :--- | :--- |
| `P04-001` | Design System, Navigation & Auth/Drive Connection UX | UI | `P03-004` | `NOT STARTED` |
| `P04-002` | Multi-Space Switcher & Space Management UX | UI | `P04-001` | `NOT STARTED` |
| `P04-003` | Accounts & Categories UX | UI | `P04-002` | `NOT STARTED` |
| `P04-004` | Transaction Entry, Same-Space Transfer & History Filter UX | UI | `P04-003` | `NOT STARTED` |

---

## P05 — Dashboard and Reports *(UI via Application API)*

| Task ID | Title | Workstream | Dependencies | Status |
| :--- | :--- | :--- | :--- | :--- |
| `P05-001` | Active Space Dashboard UI | UI | `P04-004` | `NOT STARTED` |
| `P05-002` | Space-Scoped Reports & Charts UI | UI | `P05-001` | `NOT STARTED` |
| `P05-003` | Presentation Decoupling & UI Verification Suite | UI QA | `P05-002` | `NOT STARTED` |

---

## P06 — Data Security, Backup and Recovery *(Core + Infra + UI)*

| Task ID | Title | Workstream | Dependencies | Status |
| :--- | :--- | :--- | :--- | :--- |
| `P06-001` | AppDataFolder Backup & Pre-Restore Snapshot Engine | Core + Infra | `P05-003` | `NOT STARTED` |
| `P06-002` | Independent External Export & Import Pipeline | Core + Infra | `P06-001` | `NOT STARTED` |
| `P06-003` | Backup, Export/Import & Sync Conflict Resolution UX | UI | `P06-002` | `NOT STARTED` |
| `P06-004` | Resilience, Schema & Corruption Recovery Tests | Core + Infra QA | `P06-003` | `NOT STARTED` |

---

## P07 — Regression, Audit and Release *(QA & Governance)*

| Task ID | Title | Workstream | Dependencies | Status |
| :--- | :--- | :--- | :--- | :--- |
| `P07-001` | Full End-to-End Regression & Integration Suite | QA | `P06-004` | `NOT STARTED` |
| `P07-002` | Final Architecture (`ADR-013`–`017`) & Play Policy Audit | Governance | `P07-001` | `NOT STARTED` |
| `P07-003` | Release Readiness & Final Sign-Off | Governance | `P07-002` | `NOT STARTED` |
