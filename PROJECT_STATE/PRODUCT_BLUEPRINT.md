# PRODUCT BLUEPRINT — FinPilot

**Document ID:** P00-PRODUCT  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Product Overview

**FinPilot** is an Android application (Kotlin + Jetpack Compose, developed in Google AI Studio) that enables a single owner to manage personal, household, and small-business finances cleanly in separate, non-overlapping **Spaces**, using their own Google account for authentication and their own Google Drive `AppDataFolder` for primary data persistence.

---

## 2. Multi-Space Domain Concept

Every user operates one or more **Spaces**. Each Space represents an isolated financial ledger:

| Space Type | Intended Use | Currency Rule |
| :--- | :--- | :--- |
| `PERSONAL` | Individual daily income, expenses, and personal accounts | Single currency per Space (Default: `VND`) |
| `FAMILY` | Household shared-context ledger managed by the single owner | Single currency per Space (Default: `VND`) |
| `BUSINESS` | Micro/small business cash flow managed by the single owner | Single currency per Space (Default: `VND`) |
| `OTHER` | Dedicated ring-fenced projects or savings goals | Single currency per Space (Default: `VND`) |

### Space Isolation Invariant
- Every Account, Category, Transaction, Backup snapshot, and Report belongs to **exactly one Space** (`spaceId`).
- Cross-Space transfers, cross-Space category references, and aggregated multi-Space financial truth reports are **prohibited** in MVP.

---

## 3. Approved MVP Capabilities

### 3.1 Authentication & Drive Connection
- **Google Sign-In:** Authenticate the single owner via Google Identity Services.
- **Drive Authorization:** Request Google Drive `drive.appdata` scope separately from basic sign-in.
- **Account Consistency Gate:** Before reading or writing Space data, verify the signed-in Google account identity matches the Drive-authorized account.

### 3.2 Multi-Space Management
- Create, rename, archive/deactivate (non-destructively), and switch active Spaces (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`).
- Default currency `VND` (one immutable/consistent currency per Space in MVP).

### 3.3 Accounts
- Create and manage accounts within a Space (e.g., Cash, Bank Account, E-Wallet).
- Record **Opening Balance** at account creation (explicitly NOT counted as `INCOME`).
- Display authoritative balance computed strictly by Domain Core (`Opening Balance + Confirmed Income - Confirmed Expense + Transfer In - Transfer Out`).

### 3.4 Income & Expense Transactions
- Record `INCOME` and `EXPENSE` transactions with amount (safe integer), account, category, timestamp/business date, note, and status (`DRAFT`, `CONFIRMED`, `VOIDED`).
- Support creating drafts, confirming drafts to affect balances, and voiding/reversing confirmed transactions rather than physically deleting financial history.

### 3.5 Same-Space Transfers
- Record `TRANSFER` between two distinct accounts inside the **same Space**.
- Transfers adjust source (`-amount`) and destination (`+amount`) account balances when `CONFIRMED`, while contributing `0` to Space `INCOME` or `EXPENSE`.

### 3.6 Categories
- Manage Space-scoped categories (income categories, expense categories).
- Validate category belongs to the same Space as the transaction.

### 3.7 Transaction History & Filters
- View chronological transaction history scoped to the active Space.
- Filter by date range, account, category, transaction type (`INCOME`, `EXPENSE`, `TRANSFER`), status (`DRAFT`, `CONFIRMED`, `VOIDED`), and keyword.

### 3.8 Dashboard & Reports (Per Space)
- Active Space summary: Total balance across accounts, Confirmed Income, Confirmed Expense, Net Cash Flow (`Confirmed Income - Confirmed Expense`), Account breakdown, and Category breakdown.
- All metrics strictly scoped to the active Space and `CONFIRMED` transactions only.

### 3.9 Backup, Restore, Export & Import
- **AppDataFolder Backups:** Create and restore Space backup snapshots inside `AppDataFolder`.
- **Independent Export & Import:** Export Space data (JSON bundle with schema version and integrity metadata) to user-accessible storage outside `AppDataFolder`, and import/restore from external files with strict Space and invariant validation.

---

## 4. Explicit MVP Exclusions

The following features are **strictly excluded** from MVP and must not be designed into P01–P07 MVP deliverables or UI navigation:

1. **Multi-user sharing** (collaborative editing, permissions, shared Drive folders).
2. **Bank synchronization** (automatic bank feeds, SMS scraping, Open Banking APIs).
3. **Investment / debt modules** (stock portfolios, crypto trackers, loan amortization/receivables-payables ledgers).
4. **Automatic FX conversion** (multi-currency Spaces or live exchange rate conversion).
5. **AI financial advisory** (LLM chatbots, receipt/image AI scanning, voice transcription, automated Gemini insights).

---

## 5. Reconciled Product & Platform Decisions

- **Canonical Product Identity (`P00-DOC-002`):** **FinPilot** is the single owner-approved product name (`https://github.com/hungnh06tlu-svg/FinPilot`, branch `main`). Legacy naming references have been retired.
- **Output Platform:** Android application built with **Kotlin + Jetpack Compose** in **Google AI Studio** (`ADR-018`).
- **AI Exclusion:** Initial AI Studio prompt/template AI attachments (`Gemini` / `firebase-ai`) remain **explicitly excluded from FinPilot MVP**; no AI financial advisory or Gemini SDK calls are permitted in MVP.
