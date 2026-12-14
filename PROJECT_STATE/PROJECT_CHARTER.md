# PROJECT CHARTER — FinPilot

**Document ID:** P00-CHARTER  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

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

Verification under `GOV-REPO-002`, `P00-DOC-002`, `P00-008`, `P00-008R1`, and `P00-008R2` established:
- **Canonical Repository:** `https://github.com/hungnh06tlu-svg/FinPilot`, branch `main`, verified readable via public HTTPS (`P00-DOC-002` synced at `8381cfe0469ca6e8743e425e49ed04d58a77e293`; `P00-008` at `82bc3edd108748f37904d9e4ba318fdcdfd67b44`; `P00-008R1` at `1aa21f947cb1d41f3837d562579c5725cc3855d5`; `P00-008R2` at `e997620c72bf17d4589ebf7a149f07f16a0b55d6` with `69/69` blobs matching AI Studio workspace prior to `P00-008R3`).
- **Development & Output Platform:** Developed in **Google AI Studio**; output target is an **Android application** using **Kotlin + Jetpack Compose** (`ADR-018`).
- **Workspace Git State (`FIND-002`):** The AI Studio container has no `.git` directory, no `origin` remote, and no push credentials; therefore direct `git push` from AI Studio is not possible and all governance/code updates are exported via verified unified patch + SHA-256 manifest for canonical sync.
- **Template Cleanup Scoped to `P01-001` (`FIND-003`):** The starter Android template still contains default placeholders (`My Application`, `com.example`, empty `metadata.json`) and pre-bundled Firebase/AI/`.env.example` artifacts (`CONF-001`–`CONF-004`); modification of app code, Gradle files, dependencies, and configuration remained zero during `P00` and is transferred to `P01-001`.

---

## 5. Governance & Approval Gate

- `P00-008 — FOUNDATION AUDIT & APPROVAL` passed all 13 domains (`13/13 PASS`, `3/3 VERIFIED` in `P00-008R1`), was closed as **`COMPLETE & APPROVED`** via `P00-008R2` (`SYNCED & VERIFIED ON GITHUB/MAIN` at `e997620c72bf17d4589ebf7a149f07f16a0b55d6`), and was reconciled post-sync under `P00-008R3` (`2026-12-14`).
- **`P01-001` is `READY / UNLOCKED` (`NOT STARTED`)** and requires separate explicit owner authorization to begin execution.
- All future tasks must follow `AI_GOVERNANCE.md` and `FIND-002` patch/manifest sync verification.
