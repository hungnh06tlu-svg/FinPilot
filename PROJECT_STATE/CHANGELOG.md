# CHANGELOG — FINAPP

**Document ID:** P00-CHANGELOG  
**Phase:** P00 — Foundation  
**Last Updated:** 2026-12-13  

---

## [2026-12-13] — P00-DOC-001: Foundation Documentation Consolidation

### Added
- Created `/PROJECT_STATE/` governance directory with all 17 foundation documents:
  - `PROJECT_CHARTER.md`, `PRODUCT_BLUEPRINT.md`, `ARCHITECTURE.md`, `ARCHITECTURE_DECISION_LOG.md` (`ADR-001`–`ADR-017`, including mandatory UI independence `ADR-013`–`ADR-017`)
  - `FINANCIAL_RULES.md`, `DATA_STORAGE_CONTRACT.md`, `DRIVE_SYNC_RULES.md`, `DRIVE_BACKUP_RESTORE.md`
  - `CODING_STANDARDS.md`, `AI_GOVERNANCE.md`, `MASTER_ROADMAP.md`, `DETAILED_PLAN.md`
  - `TASK_REGISTRY.md`, `CURRENT_TASK.md`, `MASTER_STATE.md`, `EVIDENCE_INDEX.md`, `CHANGELOG.md`

### Reconciled & Recorded
- Consolidated FINAPP MVP baseline: single-owner multi-Space (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`), integer money (`VND` default), `DRAFT`/`CONFIRMED`/`VOIDED` lifecycle, void/reversal immutability, same-Space transfers, Google Identity Services + Google Drive `AppDataFolder` (`drive.appdata`), and independent external Export/Import.
- Recorded exclusion of Cloud SQL, Firestore, Firebase Auth, Firebase RTDB, permanent backend server, multi-user sharing, bank sync, investments/debt, auto FX, and AI financial advisory.
- Logged workspace conflicts (`CONF-001` through `CONF-005`) between the starter Android template / prompt metadata and the approved FINAPP baseline for resolution in `P01-001`.
- Prepared `P00-008 — FOUNDATION AUDIT & APPROVAL` in `CURRENT_TASK.md` (`NOT STARTED`).

### Unchanged
- No application source files, Gradle configurations, dependencies, or deployment states were modified.
- `P00-008` and `P00` remain incomplete pending dedicated audit execution.
