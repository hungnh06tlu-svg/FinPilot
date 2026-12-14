# MASTER ROADMAP — FinPilot

**Document ID:** P00-ROADMAP  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## Phase Overview (P00 – P07)

FinPilot is structured into eight sequential phases separating **Governance (`P00`)**, **Core & Storage (`P01`–`P03`)**, **UI via Application API (`P04`–`P05`)**, **Resilience & Backup (`P06`)**, and **Verification & Release (`P07`)**.

| Phase | Name | Primary Workstream | Entry Gate | Exit Gate | Current Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **P00** | Foundation | Governance & Docs | Project initiation | All 17 docs consolidated + `P00-008` PASS & Owner Approved | `COMPLETE` |
| **P01** | Project and Storage Foundation | Core + Infra | `P00-008` `COMPLETE & APPROVED` | Clean 4-layer project skeleton, GIS + Drive OAuth, AppDataFolder repo, write queue, contracts & unit tests | `READY / UNLOCKED` *(P01-001 NOT STARTED)* |
| **P02** | Financial Core | Core (Domain + App) | `P01` COMPLETE | `Money`, `Space`, `Category`, `Transaction`, `DRAFT/CONFIRMED/VOIDED`, balance engine + full Core unit tests | `NOT STARTED` |
| **P03** | Accounts and Transfers | Core (Domain + App) | `P02` COMPLETE | Accounts, Opening Balance rules, Same-Space `TRANSFER`, filters/reports Core services + unit tests | `NOT STARTED` |
| **P04** | UI Foundation and Transaction UX | UI (Presentation) | `P03` COMPLETE | Auth/Drive connect UX, Space switcher, Accounts, Transactions & Filters via Application API only | `NOT STARTED` |
| **P05** | Dashboard and Reports | UI (Presentation) | `P04` COMPLETE | Per-Space Dashboard, Cash Flow & Category/Account Reports via Application API only | `NOT STARTED` |
| **P06** | Data Security, Backup and Recovery | Core + Infra + UI | `P05` COMPLETE | AppDataFolder backup/restore, external Export/Import, conflict recovery UX, cache invalidation tests | `NOT STARTED` |
| **P07** | Regression, Audit and Release | QA & Governance | `P06` COMPLETE | Full regression suite, ADR-013..017 compliance audit, Play policy check, Release candidate sign-off | `NOT STARTED` |

---

## Workstream Separation Principles

1. **Core-First Execution (`P01`–`P03`):**
   - Domain Core, Financial Rules, Application API contracts, and Drive Infrastructure MUST be built and proven by automated unit/contract tests **before** Presentation UI feature screens (`P04`, `P05`).
2. **Presentation Decoupling (`P04`–`P05`):**
   - Presentation consumes ONLY Application API / UI Contracts (`ADR-014`). No Drive SDK calls (`ADR-015`) and no UI-side financial truth calculations (`ADR-013`).
3. **Continuous Governance Gate:**
   - Every phase transition updates `MASTER_STATE.md`, `TASK_REGISTRY.md`, `EVIDENCE_INDEX.md`, and `CHANGELOG.md` with verifiable build/test evidence.
