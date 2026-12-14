# FINANCIAL RULES — FinPilot

**Document ID:** P00-FIN-RULES  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure — Rules Unchanged)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Monetary Representation & Arithmetic

1. **Safe Integer Arithmetic Only:**
   - All monetary quantities MUST be represented as safe signed 64-bit integers (`Long` / safe integer).
   - Floating-point types (`Float`, `Double`, IEEE-754 numbers in calculations) are **strictly prohibited** in monetary storage, balance computation, and financial reports.
   - Overflow-checked arithmetic (`Math.addExact` / `Math.subtractExact` or explicit bounds checking) must be used in Domain Core.
2. **Default Currency & Space Currency Rule:**
   - Default currency: **`VND`** (Vietnamese Dong, 0 minor decimal places; 1 integer unit = 1 VND).
   - **One currency per Space** in MVP.
   - Automatic FX conversion is **excluded** from MVP.

---

## 2. Space Isolation & Referential Integrity

1. **Supported Space Types:** `PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`.
2. **Mandatory Single-Space Ownership:** Every financial record (Account, Category, Transaction, Backup Snapshot) belongs to **exactly one** `spaceId`.
3. **Cross-Reference Validation:**
   - For `INCOME` and `EXPENSE`: `transaction.spaceId == account.spaceId == category.spaceId`.
   - For `TRANSFER`: `transaction.spaceId == fromAccount.spaceId == toAccount.spaceId`, and `fromAccountId != toAccountId`.
   - Any cross-Space reference MUST be rejected by Domain Core before state mutation.
4. **Report Scoping:** All dashboards, summaries, cash flow metrics, and category/account reports MUST be strictly scoped to the single active Space.

---

## 3. Transaction Model & Lifecycle

### 3.1 Transaction Types
- `INCOME`: Inflow into a target account within a Space (requires `accountId` and `categoryId`; affects Space income reports when `CONFIRMED`).
- `EXPENSE`: Outflow from a source account within a Space (requires `accountId` and `categoryId`; affects Space expense reports when `CONFIRMED`).
- `TRANSFER`: Movement of funds between two distinct accounts within the **same Space** (requires `fromAccountId` and `toAccountId`; MUST NOT be counted as `INCOME` or `EXPENSE`).

### 3.2 Transaction Statuses & Allowed Transitions
- `DRAFT`: Preliminary/uncommitted entry. Has **zero** impact on balances or confirmed financial reports.
  - Allowed transitions: `DRAFT -> CONFIRMED`, `DRAFT -> VOIDED` (or discard draft before confirmation).
- `CONFIRMED`: Authoritative committed financial entry. Affects account balances and reports.
  - Allowed transitions: `CONFIRMED -> VOIDED` (or explicit reversal entry referencing the original `CONFIRMED` transaction).
- `VOIDED`: Cancelled/invalidated financial entry. Has **zero** impact on current balances while remaining preserved in ledger history.
  - Terminal status: `VOIDED` cannot transition back to `CONFIRMED` or `DRAFT`.

### 3.3 History Preservation (No Physical Deletion of Confirmed History)
- Physical deletion of `CONFIRMED` (or historically confirmed/voided) financial records is **prohibited**.
- Corrections to confirmed transactions MUST use **voiding** (`CONFIRMED -> VOIDED`) and/or creating a new **reversal/replacement transaction** linked by `replacesTransactionId` / `reversedTransactionId`.

---

## 4. Authoritative Balance & Cash Flow Formulas

### 4.1 Opening Balance Rule
- Each Account has an `openingBalance` (safe integer, `>= 0` or explicitly signed if credit/overdraft is permitted by account validation, default `0`).
- **Opening Balance is NOT Income.** It MUST never appear in `Confirmed Income` totals or period cash-flow income charts.

### 4.2 Authoritative Account Balance Formula
Only `CONFIRMED` transactions affect balances:

```
Balance(account) =
    OpeningBalance(account)
  + Sum(CONFIRMED INCOME where accountId == account.id)
  - Sum(CONFIRMED EXPENSE where accountId == account.id)
  + Sum(CONFIRMED TRANSFER where toAccountId == account.id)
  - Sum(CONFIRMED TRANSFER where fromAccountId == account.id)
```

### 4.3 Authoritative Space Cash Flow & Net Worth Formulas
For active Space `S`:
- **Total Space Balance:** `Sum over all accounts in S of Balance(account)`
- **Confirmed Income (Period):** `Sum(CONFIRMED INCOME in S within period)`
- **Confirmed Expense (Period):** `Sum(CONFIRMED EXPENSE in S within period)`
- **Net Cash Flow (Period):** `Confirmed Income - Confirmed Expense`
- **Transfer Invariant:** Because every `TRANSFER` in `S` adds `+amount` to `toAccount` and `-amount` to `fromAccount` within `S`, internal transfers have **net zero** impact on `Total Space Balance`, `Confirmed Income`, `Confirmed Expense`, and `Net Cash Flow`.

---

## 5. Validation Invariants (Domain Core Enforced)

1. Transaction `amount` MUST be strictly positive (`amount > 0`) for `INCOME`, `EXPENSE`, and `TRANSFER`.
2. UI MUST NEVER independently calculate authoritative balances or override Domain Core results (`ADR-013`, `ADR-014`).
3. Every imported or restored Space snapshot MUST pass full Space referential integrity and balance invariant validation before replacing active state.
