# DRIVE BACKUP, RESTORE, EXPORT & IMPORT — FinPilot

**Document ID:** P00-BACKUP-RESTORE  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Purpose & Threat Model

Because Google Drive `AppDataFolder` is hidden from users and can be permanently deleted if a user disconnects FinPilot or clears hidden app data in Google Drive settings, FinPilot requires a **two-tier resilience model**:
1. **In-Drive Backups (`AppDataFolder`):** Fast recovery from accidental edits, schema migrations, or sync conflicts.
2. **Independent External Export / Import (Outside `AppDataFolder`):** Complete protection against `AppDataFolder` deletion, Google account loss, or device-level recovery.

---

## 2. In-Drive Backups (`AppDataFolder`)

### 2.1 Backup File Naming & Structure
- Per-Space backup: `backup_<spaceId>_<yyyyMMddTHHmmssZ>_rev<revision>.json`
- Full snapshot backup (optional multi-Space bundle): `backup_full_<yyyyMMddTHHmmssZ>.json`
- Each backup file wraps:
  - `schemaVersion`, `format` (`finpilot.backup.v1`)
  - `createdAtUtc`, `trigger` (`MANUAL` | `PRE_RESTORE` | `PRE_MIGRATION` | `CONFLICT_SAFETY`)
  - `spaceId` (or `spaces` array for full snapshot)
  - `payload` (exact validated Space ledger snapshot)
  - `sha256Checksum` (computed over canonical payload)

### 2.2 Retention Policy
- Retain automatic safety backups (`PRE_RESTORE`, `PRE_MIGRATION`, `CONFLICT_SAFETY`) and manual backups up to a bounded rolling cap per Space (e.g., latest 10 automatic + latest 10 manual backups) to respect user Drive storage quota.
- Never delete the newest verified backup before a new backup completes upload and verification.

---

## 3. Independent Export & Import (Outside `AppDataFolder`)

### 3.1 Export Requirements
- User can export either a **single active Space** or **all owned Spaces** to a user-chosen local location (Android Storage Access Framework `ACTION_CREATE_DOCUMENT` / shareable `.json` bundle — zero broad storage permissions required).
- Exported bundle includes:
  - `format`: `"finpilot.export.v1"`
  - `schemaVersion`
  - `exportedAtUtc`
  - `sourceSpaceCount`
  - `spaces`: Complete self-contained Space payloads (`space`, `accounts`, `categories`, `transactions`)
  - `sha256Checksum` & record counts for tamper/corruption detection.
- Export files contain **zero Drive file IDs as mandatory dependencies** and **zero UI state**, guaranteeing portability across accounts, devices, and future UI versions (`ADR-016`).

### 3.2 Import Requirements
- User selects an external export file via zero-permission system document picker (`ACTION_OPEN_DOCUMENT`).
- **Pre-Import Validation Pipeline (Application + Domain Core):**
  1. Parse JSON and verify `format` + `schemaVersion` compatibility (run forward migration if older supported version; reject unsupported newer versions).
  2. Verify `sha256Checksum` if present; reject corrupted or truncated files.
  3. Validate every Space, Account, Category, and Transaction against **Domain Financial Rules**:
     - Integer-only monetary values (`openingBalance`, positive `amount`).
     - Valid transaction types (`INCOME`, `EXPENSE`, `TRANSFER`) and statuses (`DRAFT`, `CONFIRMED`, `VOIDED`).
     - Strict Space Isolation (`spaceId` match on every entity and reference).
     - Same-Space distinct accounts on `TRANSFER`.
  4. Recalculate and verify all account balances using Domain Core.

---

## 4. Restore & Import Modes

When restoring from an `AppDataFolder` backup or importing an external export file:

1. **Mandatory Pre-Restore Safety Snapshot:** Before overwriting any existing active Space in `AppDataFolder`, automatically create a `PRE_RESTORE` backup of the current remote Space state (if present).
2. **Explicit User Confirmation:** Show a preview summary (Space name, type, currency, account count, transaction count, backup timestamp) before applying.
3. **Supported Modes:**
   - **Restore Existing Space:** Replaces target Space's data file after `PRE_RESTORE` backup, increments `revision` strictly above previous remote revision, and updates `manifest.json` metadata if needed.
   - **Import as New Space (Safe Non-Destructive Mode):** Assigns a fresh `spaceId` (remapping internal `spaceId` references consistently inside Domain/Application) so existing Spaces are untouched.
4. **Post-Restore Verification:** Re-read/re-verify Space invariants, invalidate any optional local cache for that Space, and recompute authoritative balances via Domain Core.
