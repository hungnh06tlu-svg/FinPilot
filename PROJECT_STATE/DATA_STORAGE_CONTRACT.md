# DATA STORAGE CONTRACT — FinPilot

**Document ID:** P00-STORAGE  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Storage Architecture Overview

FinPilot operates a **zero-backend, user-owned file storage architecture** using the owner's Google Drive `AppDataFolder`.

- **API:** Google Drive API (v3).
- **OAuth Scope:** `https://www.googleapis.com/auth/drive.appdata` (strictly least-privilege; no broad `drive` or `drive.file` access required for primary storage).
- **Primary Location:** `AppDataFolder` (`spaces="appDataFolder"`).
- **Optional Local Cache:** Optional **Android non-authoritative local cache** only inside Infrastructure (`Room` or `DataStore` are technical candidates to evaluate in `P01`, not automatically approved). **Drive `AppDataFolder` is the sole cloud source of truth.**

### Strictly Excluded Storage & Backend Technologies
The following are **prohibited** in FinPilot MVP:
- Cloud SQL
- Cloud Firestore
- Firebase Authentication
- Firebase Realtime Database
- Permanent custom backend server
- Any unapproved paid infrastructure

---

## 2. Explicit Drive Storage Limitations (File Storage != RDBMS)

Google Drive is **object/file storage, NOT a relational database**. All specifications and implementations MUST explicitly respect these facts:
1. **No SQL Transactions:** There is no multi-record ACID transaction across files or inside partial file patches.
2. **No Strong Compare-and-Swap (CAS) Guarantee Across Files:** Drive file updates cannot atomically lock and commit `manifest.json` + `space_<id>.json` together.
3. **No Atomic Multi-File Updates:** A crash or network failure between updating `space_<id>.json` and updating `manifest.json` can leave metadata temporarily stale; recovery/reconciliation must resolve this deterministically.

---

## 3. AppDataFolder File Layout

FinPilot uses **one primary data file per Space**, indexed by a central **manifest**, plus **backup files**:

```
appDataFolder/
├── manifest.json                         # Global Space registry, active Space pointer, schema & file index
├── space_<spaceId>.json                  # Primary authoritative ledger file for Space <spaceId>
└── backups/ (or flat naming in appDataFolder with prefix)
    ├── backup_<spaceId>_<utcTs>.json     # Point-in-time Space backup snapshot
    └── backup_full_<utcTs>.json          # Optional full multi-Space backup snapshot
```

> **Note on Drive AppDataFolder Flat/Folder Naming:** Because Drive `AppDataFolder` supports file `name` and optional `appProperties` metadata cleanly without complex deep folder trees, logical prefixes (`manifest.json`, `space_<spaceId>.json`, `backup_<spaceId>_<utcTs>.json`) or a single `backups` subfolder inside `appDataFolder` are permitted; exact Drive file IDs are cached in memory/local cache and always resolvable by exact file name + `appProperties`.

---

## 4. Schema Contracts & Versioning

Every persisted JSON file MUST include top-level schema metadata:

```json
{
  "schemaVersion": 1,
  "format": "finpilot.space.v1",
  "revision": 42,
  "updatedAtUtc": "2026-12-13T21:43:00Z"
}
```

### 4.1 `manifest.json` Contract (`finpilot.manifest.v1`)
- `schemaVersion`: Integer (`1` for initial baseline).
- `format`: `"finpilot.manifest.v1"`.
- `ownerAccountId`: Verified Google account subject/identifier (`sub` or normalized account key — never trust unverified display name alone).
- `manifestRevision`: Monotonic integer incremented on manifest write.
- `updatedAtUtc`: ISO-8601 UTC timestamp.
- `activeSpaceId`: Currently selected Space ID (nullable only before first Space creation).
- `spaces`: Array of Space index descriptors:
  - `spaceId` (UUID/stable ID)
  - `name`
  - `type` (`PERSONAL` | `FAMILY` | `BUSINESS` | `OTHER`)
  - `currency` (default `"VND"`)
  - `primaryFileName` (`"space_<spaceId>.json"`)
  - `driveFileId` (cached Drive file ID, optional/reconcilable)
  - `lastKnownRevision` (integer)
  - `archived` (boolean)
  - `createdAtUtc`, `updatedAtUtc`

### 4.2 `space_<spaceId>.json` Contract (`finpilot.space.v1`)
- `schemaVersion`: Integer (`1`).
- `format`: `"finpilot.space.v1"`.
- `spaceId`: Must match filename and internal records (`Space Isolation`).
- `space`: `{ spaceId, name, type, currency, archived, createdAtUtc, updatedAtUtc }`.
- `revision`: Monotonic integer incremented on every committed Space write.
- `lastClientOperationId`: UUID of the last committed mutation (for idempotency/duplicate detection).
- `accounts`: Array of Account records (`accountId`, `spaceId`, `name`, `accountType`, `openingBalance` as safe integer, `archived`, `createdAtUtc`, `updatedAtUtc`).
- `categories`: Array of Category records (`categoryId`, `spaceId`, `name`, `kind`: `INCOME` | `EXPENSE`, `archived`, `createdAtUtc`, `updatedAtUtc`).
- `transactions`: Array of Transaction records (`transactionId`, `spaceId`, `type`: `INCOME` | `EXPENSE` | `TRANSFER`, `status`: `DRAFT` | `CONFIRMED` | `VOIDED`, `amount` positive safe integer, `accountId` / `fromAccountId` / `toAccountId`, `categoryId`, `occurredAtUtc`, `note`, `clientOperationId`, `reversedTransactionId`, `createdAtUtc`, `updatedAtUtc`, `confirmedAtUtc`, `voidedAtUtc`).
- `integrity`: `{ sha256Checksum, accountCount, categoryCount, transactionCount }`.

> **UI Independence Constraint (`ADR-016`):** Persisted JSON schemas MUST NOT contain UI theme tokens, route names, widget coordinates, or formatted currency display strings.

### 4.3 Schema Versioning Rules
1. Every reader MUST inspect `schemaVersion` before deserialization.
2. If `file.schemaVersion < CURRENT_SCHEMA_VERSION`, Infrastructure/Application runs a deterministic forward migration (after creating an automatic pre-migration backup in `AppDataFolder`).
3. If `file.schemaVersion > SUPPORTED_MAX_VERSION`, the app MUST **refuse to overwrite** the file and display an explicit "App update required to open newer schema" error.

---

## 5. Optional Android Local Cache Rules

- **Android non-authoritative local cache** inside Infrastructure is **strictly optional** and **non-authoritative** (`Room` or `DataStore` remain technical options to evaluate in `P01`, not pre-approved).
- Cache entries MUST store `(spaceId, cachedRevision, driveModifiedTime, driveMd5Checksum, payload)`.
- On any account switch, sign-out, or integrity mismatch, local cache MUST be invalidated and purged.
