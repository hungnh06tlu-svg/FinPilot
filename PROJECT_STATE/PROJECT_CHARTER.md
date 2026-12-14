# PROJECT CHARTER — FINAPP

**Document ID:** P00-CHARTER  
**Phase:** P00 — Foundation  
**Task:** P00-DOC-001  
**Status:** APPROVED BASELINE (Pending P00-008 Audit)  
**Last Updated:** 2026-12-13  

---

## 1. Project Identity & Purpose

**FINAPP** is a single-owner personal and small-entity financial management application focused on accurate tracking of **income, expenses, cash flow, accounts, transfers, and financial reports** across strictly isolated **Spaces**.

The project is governed by strict architectural separation between Financial Truth (Domain Core + Application) and Presentation (UI), ensuring the user interface can be redesigned or replaced without modifying financial invariants, data schemas, or storage mechanics.

---

## 2. Core Objectives

1. **Financial Accuracy & Integrity:** Enforce integer-only money arithmetic (default currency `VND`), immutable financial history (void/reversal instead of physical deletion of confirmed records), and deterministic balance calculation.
2. **Strict Space Isolation:** Allow one owner to manage independent Spaces (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`) where every financial record belongs to exactly one Space and cross-Space contamination is prevented structurally.
3. **Zero-Backend User-Owned Cloud Storage:** Authenticate via Google Identity Services and store Space data inside the owner's Google Drive `AppDataFolder` (`https://www.googleapis.com/auth/drive.appdata`), with no permanent backend server or paid cloud database in MVP.
4. **UI Independence:** Keep Domain Core and Financial Rules completely independent of UI frameworks, Google APIs, and storage implementations, communicating exclusively through a stable Application API / UI Contract.
5. **Data Portability & Resilience:** Provide explicit backup, restore, and independent user-controlled export/import outside `AppDataFolder` to mitigate hidden-folder deletion risks.

---

## 3. Scope Boundaries

### 3.1 Approved MVP Scope
- Google Sign-In (Google Identity Services) and separate Google Drive authorization (`drive.appdata`), with verified account matching.
- Multi-Space management (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`), one currency per Space (default `VND`).
- Accounts per Space (with opening balance distinct from income).
- Income and expense tracking (`DRAFT`, `CONFIRMED`, `VOIDED`).
- Same-Space transfers between accounts (`TRANSFER`, neutral to income/expense).
- Categories per Space.
- Transaction history and filtering.
- Dashboard and financial reports strictly scoped to the active Space.
- Backup, restore, export, and import.

### 3.2 Explicit Exclusions (Out of MVP Scope)
- Multi-user sharing or collaborative Spaces.
- Bank synchronization / Open Banking integrations.
- Investment, portfolio, loan, or debt management modules.
- Automatic foreign exchange (FX) conversion.
- AI financial advisory, chatbots, or generative AI features.
- Cloud SQL, Cloud Firestore, Firebase Authentication, Firebase Realtime Database.
- Permanent backend server for MVP.
- Unapproved paid infrastructure.

---

## 4. Current Workspace Baseline (Observed on 2026-12-13)

Inspection of the current workspace during `P00-DOC-001` established:
- **Runtime Template Present:** An uninitialized Android (Kotlin + Jetpack Compose) Gradle template exists at workspace root (`/app/build.gradle.kts`, `/app/src/main/java/com/example/MainActivity.kt`, `/metadata.json` with empty `name`/`description`).
- **Git / GitHub Status:** No `.git` directory exists in the workspace (`fatal: not a git repository`). No branch or remote (`GitHub/main`) is accessible from this environment.
- **Prior Governance Docs:** None existed prior to `P00-DOC-001` (no `/PROJECT_STATE/`, no `README.md`).
- **Identified Conflicts:** The starter Android template includes Firebase BoM (`firebase-ai`, `firebase-appcheck-*`, and commented `firebase-firestore` / `firebase-auth`), a `.env.example` referencing `GEMINI_API_KEY`, and initial prompt metadata mentioning FinPilot/AI features. Per `P00-DOC-001`, these are **superseded and excluded** from FINAPP MVP; template cleanup and dependency realignment are deferred to `P01`.

---

## 5. Governance & Approval Gate

- No Phase `P01` implementation may begin until `P00-008 — FOUNDATION AUDIT & APPROVAL` is executed and passed with verifiable evidence.
- All future tasks must follow `AI_GOVERNANCE.md`.
