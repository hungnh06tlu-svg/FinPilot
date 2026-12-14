# DRIVE SYNC RULES — FinPilot

**Document ID:** P00-DRIVE-SYNC  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Authentication & Account-Match Verification

1. **Separated Flows:**
   - **Step A — Google Sign-In:** Authenticate user identity via Google Identity Services (`sub`, `email`).
   - **Step B — Drive Authorization:** Request Google Drive scope `https://www.googleapis.com/auth/drive.appdata` separately.
2. **Mandatory Account-Match Guard:**
   - Before any Drive read or write, verify via Google Drive `about.get` (user email / permissionId) or token identity that the **Drive-authorized Google account matches the signed-in Google account**.
   - If a mismatch is detected, **halt all Drive operations immediately**, block local cache writes for that session, and prompt the user to re-authorize Drive with the matching account.

---

## 2. AppDataFolder Visibility & Deletion Risks

1. **Hidden from User UI:** `AppDataFolder` is invisible in the standard Google Drive file browser ("My Drive"); users only see total app storage usage under Google Drive *Settings -> Manage Apps*.
2. **Permanent Deletion Risk:** If the user selects *"Disconnect from Drive"* or *"Delete hidden app data"* in Google Drive settings, Google permanently purges the entire `AppDataFolder` (including `manifest.json`, all `space_*.json` files, and internal backups) without sending files to Drive Trash.
3. **Mandatory Mitigation:** FinPilot MUST provide user-initiated **Export/Import independent of `AppDataFolder`** (see `DRIVE_BACKUP_RESTORE.md`) and clearly educate users that external exports are required for disaster recovery against Drive app-data clearing.

---

## 3. Drive Quota & Rate Limits

1. **Storage Quota:** `AppDataFolder` counts against the user's personal Google Drive storage quota. JSON files for FinPilot are compact, but unbounded backup retention can waste quota; enforce backup retention/pruning rules (see `DRIVE_BACKUP_RESTORE.md`).
2. **API Rate Limits & Quotas:** Google Drive API enforces per-project and per-user QPS limits (`403 userRateLimitExceeded`, `403 rateLimitExceeded`, `429 Too Many Requests`).
3. **Mitigations:**
   - Batch all changes within a Space operation into a single `space_<spaceId>.json` upload rather than per-record API calls.
   - Cache Drive `fileId`, `headRevisionId` / `version`, and `md5Checksum` in session memory to minimize redundant `files.list` calls.
   - Respect `Retry-After` headers and apply exponential backoff with jitter (`base * 2^attempt + jitter`, capped retries).

---

## 4. Serialized Writes (Single-Writer Queue)

1. **Per-Resource Write Queue:** All mutating operations targeting `manifest.json` or any `space_<spaceId>.json` MUST pass through a **sequential serialized write queue** (mutex / FIFO coroutine channel or actor) inside Infrastructure/Application.
2. **No Concurrent Overlapping Uploads:** A second write to the same Space or manifest MUST wait until the active upload/verification cycle completes or fails.
3. **Multi-File Ordering Rule:** Because Drive does NOT support atomic multi-file updates:
   - When creating a new Space: write `space_<spaceId>.json` first, then update `manifest.json`. If manifest update fails, reconciliation can detect/recover or retry updating `manifest.json` idempotently.
   - When updating transactions/accounts inside an existing Space: write ONLY `space_<spaceId>.json` whenever manifest metadata (`name`, `type`, `currency`, `archived`) has not changed.

---

## 5. Conflict Detection

Because Drive lacks strong multi-file CAS or SQL locks, conflict detection uses **optimistic pre-write verification**:

1. Every Space load records `(driveFileId, remoteVersion / headRevisionId, remoteModifiedTime, remoteMd5Checksum, localLoadedRevision)`.
2. Before uploading an updated `space_<spaceId>.json`:
   - Fetch remote file metadata (`fields=id,version,headRevisionId,modifiedTime,md5Checksum`).
   - Compare remote `version` / `headRevisionId` / `md5Checksum` against the snapshot loaded at read time (and pass `If-Match` / ETag HTTP header where supported by Drive media upload).
3. **On Conflict Detected (remote changed by another session/device):**
   - **NEVER silently overwrite remote data.**
   - Abort the upload cleanly, surface a structured `SyncConflict` state via Application API to Presentation, preserve the user's pending local draft/changes safely in staging, and guide recovery (refresh remote + review/re-apply or save conflict backup snapshot first).
4. **Duplicate File Guard:** On `files.list` in `appDataFolder`, if duplicate `manifest.json` or `space_<spaceId>.json` files are ever detected (due to prior uncoordinated client creation), select deterministically by highest valid `revision` + `modifiedTime`, back up the alternate copy before consolidation, and surface an audit warning.

---

## 6. Safe Retry & Duplicate Prevention

1. **Idempotent Client Operation IDs (`clientOperationId`):**
   - Every mutating command (create account, create/confirm/void transaction) generates a stable UUID `clientOperationId` in Application before entering the write queue.
   - `space_<spaceId>.json` records `clientOperationId` on transactions and `lastClientOperationId` on the Space document.
2. **Safe Retry Policy:**
   - Retry automatically ONLY on transient transport/rate-limit errors (`429`, `500`, `502`, `503`, `504`, network timeout).
   - NEVER auto-retry `401`/`403` auth mismatches, `400` validation failures, or `412`/revision conflicts.
3. **Post-Timeout Verification:**
   - If a network timeout occurs after sending an upload, re-fetch remote metadata/file before retrying. If `lastClientOperationId` or the transaction's `clientOperationId` is already present remotely, treat the write as succeeded (preventing duplicate transactions).
