# PROJECT CHARTER — FinPilot

**Document ID:** P00-CHARTER  
**Phase:** P00 — Foundation  
**Task:** P00-DOC-002 (Reconciled from P00-DOC-001)  
**Status:** APPROVED BASELINE (Pending P00-008 Audit)  
**Last Updated:** 2026-12-13  

---

## 1. Project Identity & Purpose

**FinPilot** is a single-owner personal and small-entity financial management Android application (Kotlin + Jetpack Compose, developed in Google AI Studio) focused on accurate tracking of **income, expenses, cash flow, accounts, transfers, and financial reports** across strictly isolated **Spaces**.

The canonical source-of-truth repository is `https://github.com/hungnh06tlu-svg/FinPilot` (branch `main`).

The project is governed by strict architectural separation between Financial Truth (Domain Core + Application) and Presentation (UI), ensuring the user interface can be redesigned or replaced without modifying financial invariants, data schemas, or storage mechanics.

---

## 2. Core Objectives

1. **Financial Accuracy & Integrity:** Enforce integer-only money arithmetic (default currency `VND`), immutable financial history (void/reversal instead of physical deletion of confirmed records), and deterministic balance calculation.
2. **Strict Space Isolation:** Allow one owner to manage independent Spaces (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`) where every financial record belongs to exactly one Space and cross-Space contamination is prevented structurally.
3. **Zero-Backend User-Owned Cloud Storage:** Authenticate via Google Identity Services and store Space data inside the owner's Google Drive `AppDataFolder` (`https://www.googleapis.com/auth/drive.appdata`), with no permanent backend server or paid cloud database in MVP.
4. **UI Independence:** Keep Domain Core and Financial Rules completely independent of UI frameworks, Android framework, Google APIs, and storage implementations, communicating exclusively through a stable Application API / UI Contract.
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

## 4. Current Workspace & Repository Baseline

Verification under `GOV-REPO-002` and `P00-DOC-002` established:
- **Canonical Repository:** `https://github.com/hungnh06tlu-svg/FinPilot`, branch `main`, verified readable via public HTTPS (`HEAD` at `1f47da5ae437115b35c22d79b2bf19d4c67cfcbd`, 57/57 blobs matched AI Studio workspace before `P00-DOC-002` edits).
- **Development & Output Platform:** Developed in **Google AI Studio**; output target is an **Android application** using **Kotlin + Jetpack Compose** (`ADR-018`).
- **Workspace Git State:** The AI Studio container has no `.git` directory, no `origin` remote, and no push credentials; therefore direct `git push` from AI Studio is not possible and documentation updates are exported via patch/manifest for canonical sync.
- **Template Cleanup Deferred to `P01`:** The starter Android template still contains default placeholders (`My Application`, `com.example`, empty `metadata.json`) and pre-bundled Firebase/AI/`.env.example` artifacts; modification of app code, Gradle files, dependencies, and configuration remains prohibited during `P00`.

---

## 5. Governance & Approval Gate

- No Phase `P01` implementation may begin until `P00-008 — FOUNDATION AUDIT & APPROVAL` is executed and passed with verifiable evidence.
- All future tasks must follow `AI_GOVERNANCE.md`.
