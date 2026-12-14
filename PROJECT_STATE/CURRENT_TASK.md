# CURRENT TASK — FINAPP

**Active Next Task ID:** `P00-008`  
**Title:** `P00-008 — FOUNDATION AUDIT & APPROVAL`  
**Phase:** `P00 — Foundation`  
**Status:** `NOT STARTED` *(Prepared by `P00-DOC-001`; DO NOT mark COMPLETE until dedicated audit execution passes)*  
**Last Updated:** 2026-12-13  

---

## 1. Handoff Context

- `P00-DOC-001` (Foundation Documentation Consolidation) consolidated all 17 governance documents inside `/PROJECT_STATE/`.
- **Phase `P00` is NOT yet complete** and **`P01` is NOT authorized to start** until `P00-008` is executed, audited, and explicitly approved with verifiable evidence.

---

## 2. P00-008 — FOUNDATION AUDIT & APPROVAL Specification

### 2.1 Dependencies (Prerequisites)
- `P00-DOC-001` completed with all 17 `/PROJECT_STATE/` documents present and internally consistent.
- Access to workspace root files (`/app/build.gradle.kts`, `/.env.example`, `/metadata.json`, `/app/src/main/res/values/strings.xml`, `/settings.gradle.kts`) and Git/GitHub inspection (when available).

### 2.2 Required Audit Scope (13 Mandatory Domains)

`P00-008` MUST independently audit and record evidence for every domain below:

1. **Product Consistency:**
   - `PROJECT_CHARTER.md` and `PRODUCT_BLUEPRINT.md` align on single-owner multi-Space (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`), 9 MVP features, and 5 excluded capabilities (no multi-user sharing, bank sync, investments/debt, auto FX, AI advisory).
   - Product name/title reconciliation (`FINAPP` vs workspace template `My Application` / prompt `FinPilot`) documented with action item for `P01-001`.
2. **Layered Architecture:**
   - `ARCHITECTURE.md` defines Presentation, Application, Domain Core, and Infrastructure with exact responsibilities and prohibited dependency arrows.
3. **UI / Core Independence:**
   - `ADR-013`, `ADR-014`, `ADR-015`, `ADR-016`, `ADR-017` present in `ARCHITECTURE_DECISION_LOG.md`, each containing Context, Decision, Rationale, Consequences, and Status, with no false GitHub commit claims.
4. **Financial Rules:**
   - `FINANCIAL_RULES.md` enforces safe integer arithmetic, `VND` default, 1 currency per Space, `INCOME`/`EXPENSE`/`TRANSFER`, `DRAFT`/`CONFIRMED`/`VOIDED`, only `CONFIRMED` affects balances, Opening Balance != Income, exact Balance formula, same-Space transfer neutrality, void/reversal over physical delete, and Space-scoped reports.
5. **Drive Storage Contract:**
   - `DATA_STORAGE_CONTRACT.md` & `DRIVE_SYNC_RULES.md` enforce `drive.appdata`, `AppDataFolder`, `manifest.json` + `space_<spaceId>.json` + backups, `schemaVersion`, serialized write queue, conflict detection, safe retry/idempotency, AppDataFolder visibility/deletion risks, quota/rate limits, optional non-authoritative cache only (IndexedDB/local cache concept reconciled), and explicitly reject SQL transactions / strong CAS / atomic multi-file updates.
6. **Authentication & Authorization:**
   - Google Identity Services Sign-In and Drive `drive.appdata` authorization separated; mandatory signed-in account == Drive-authorized account verification documented.
7. **Space Isolation:**
   - Single-Space ownership enforced across data schemas, Domain rules, Application contracts, Balance/Transfer logic, Reports, and Backup/Import.
8. **Cost Governance:**
   - Zero-backend MVP confirmed; Cloud SQL, Firestore, Firebase Auth, Firebase RTDB, permanent backend servers, and unapproved paid infrastructure strictly excluded; existing template Firebase/AI deps flagged for `P01-001` removal.
9. **Backup & Restore:**
   - `DRIVE_BACKUP_RESTORE.md` covers AppDataFolder backups, pre-restore safety snapshots, independent external Export/Import outside `AppDataFolder`, checksums, and validation before restore.
10. **AI Governance:**
    - `AI_GOVERNANCE.md` defines pre-task (6 steps), during-task (6 rules), post-task (10 report sections), and strict evidence-before-COMPLETE gate.
11. **Roadmap & Detailed Tasks:**
    - `MASTER_ROADMAP.md`, `DETAILED_PLAN.md`, and `TASK_REGISTRY.md` cover `P00`–`P07`, separate Core vs UI workstreams, include all 11 required P01 topics, keep P02/P03 Core-first/UI-independent, and route P04/P05 strictly through Application API.
12. **Repository Documentation:**
    - All 17 files in `/PROJECT_STATE/` exist, contain no placeholder stubs, no contradictions, and match actual workspace reality (zero app code modified during P00).
13. **GitHub/main Reconciliation (Where Accessible):**
    - Verify whether `.git` / `GitHub/main` is accessible at `P00-008` execution time; if inaccessible, record `UNVERIFIED / NOT ACCESSIBLE` honestly and block claiming remote sync.

---

### 2.3 P00-008 Audit Checklist

- [ ] Verify all 17 `/PROJECT_STATE/*.md` files exist and are non-empty.
- [ ] Cross-check terminology & invariants across Charter, Blueprint, Architecture, ADRs, Financial Rules, Storage, Sync, Backup/Restore, Coding Standards, Plan, and Registry.
- [ ] Verify zero unauthorized changes to `/app/`, `/build.gradle.kts`, `/settings.gradle.kts`, `/gradle/`, `/.env.example`, `/metadata.json`.
- [ ] Verify template conflict list (Firebase deps in `app/build.gradle.kts`, `GEMINI_API_KEY` in `.env.example`, `My Application`/`FinPilot` vs `FINAPP`, IndexedDB vs Android local cache adapter) is explicitly tracked for `P01-001`.
- [ ] Verify `git status` / `GitHub/main` accessibility status and record actual output.
- [ ] Confirm exit criteria and issue explicit GO / NO-GO decision for unlocking `P01`.

---

### 2.4 P00-008 Acceptance Criteria & Evidence Requirements

`P00-008` may ONLY be marked `COMPLETE` when:
1. Every item in the 13-domain audit checklist above passes with zero unresolved `CRITICAL` contradictions.
2. Verifiable command/inspection evidence (directory listings, cross-document grep/checks, unchanged application file verification, git check output) is logged in `EVIDENCE_INDEX.md`.
3. `MASTER_STATE.md`, `TASK_REGISTRY.md`, `CHANGELOG.md`, and `CURRENT_TASK.md` are updated to record `P00-008` `COMPLETE`, `P00` `COMPLETE`, and transition `CURRENT_TASK.md` to `P01-001`.
