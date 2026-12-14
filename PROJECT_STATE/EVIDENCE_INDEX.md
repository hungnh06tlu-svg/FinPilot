# EVIDENCE INDEX — FinPilot

**Document ID:** P00-EVIDENCE  
**Phase:** P00 — Foundation  
**Last Updated:** 2026-12-13  

---

## Evidence Entries

### `EVID-P00-DOC-001` — Foundation Documentation Consolidation (2026-12-13)
- **Task:** `P00-DOC-001` (Strict Governance / Documentation Only)
- **Historical Record:** Created the initial 17 `/PROJECT_STATE/*.md` governance documents and recorded zero edits to `/app/**`, Gradle configs, `.env.example`, `.gitignore`, or `metadata.json`. Initial local `git status` returned `fatal: not a git repository`.
- **Supersession Note:** Legacy naming (`FINAPP`) and the assumption that `GitHub/main` was inaccessible were audited under `GOV-REPO-002` and superseded by `EVID-P00-DOC-002`.

### `EVID-GOV-REPO-002` — Canonical Repository Reconciliation Audit (2026-12-13)
- **Task:** `GOV-REPO-002` (Strict Read-Only Audit)
- **Canonical Remote Verified:** `https://github.com/hungnh06tlu-svg/FinPilot`, branch `main` (public HTTPS HTTP `200`).
- **HEAD Commit Verified:** `1f47da5ae437115b35c22d79b2bf19d4c67cfcbd` (`2026-12-14T06:13:42Z` — `feat: initial Android app setup and configuration`).
- **Tree & Content Verification:**
  - `57/57` blobs on `GitHub/main` matched AI Studio workspace 100% by Git blob SHA-1 (`0` missing, `0` diffs; workspace had only 2 extra keystore files `debug.keystore`, `debug.keystore.base64`).
  - `17/17` `/PROJECT_STATE/*.md` files matched 100% byte-for-byte by SHA-256.
  - Connectivity verified: public read works (`git ls-remote`, GitHub API, raw fetch), while workspace lacks `.git`, `origin` remote, SSH keys, `gh`, and write tokens (cannot push directly).
- **Gate Result:** `BLOCKED — REPOSITORY RECONCILIATION` (due to `FINAPP` vs `FinPilot` mismatch and outdated GitHub status in `P00-DOC-001` docs).

### `EVID-P00-DOC-002` — Canonical Identity & Platform Reconciliation (2026-12-13)
- **Task:** `P00-DOC-002` (Controlled Documentation Update)
- **Pre-Execution Check:** Verified `GitHub/main` HEAD remained `1f47da5ae437115b35c22d79b2bf19d4c67cfcbd` and all 17 `/PROJECT_STATE/*.md` workspace files matched `GitHub/main` SHA-256 hashes 100% prior to edits.
- **Reconciliation Applied:**
  - Standardized canonical product name **FinPilot** and schema prefixes `finpilot.manifest.v1`, `finpilot.space.v1`, `finpilot.backup.v1`, `finpilot.export.v1` across `/PROJECT_STATE/`.
  - Recorded `ADR-018` (Google AI Studio dev env, Android Kotlin + Jetpack Compose output, Android non-authoritative local cache replacing `IndexedDB`, preserving historical text of `ADR-001`–`ADR-017`).
  - Updated `MASTER_STATE.md`, `CURRENT_TASK.md`, `TASK_REGISTRY.md`, `MASTER_ROADMAP.md`, `EVIDENCE_INDEX.md`, `CHANGELOG.md` with verified `GitHub/main` state.
- **Deliverables Generated (inside `/PROJECT_STATE/`):**
  - Reconciled 17 `/PROJECT_STATE/*.md` files.
  - `/PROJECT_STATE/P00-DOC-002.patch` (unified diff against base commit `1f47da5ae437115b35c22d79b2bf19d4c67cfcbd`).
  - `/PROJECT_STATE/P00-DOC-002-MANIFEST.md` (file inventory, reasons, SHA-256 hashes).
  - `/PROJECT_STATE/P00-DOC-002-REPORT.md` (complete execution report).
- **Non-Modification Verification:** Zero edits to `/app/**`, Gradle configs, dependencies, `applicationId`, `namespace`, `.env.example`, `metadata.json`, keystores, or secrets. `P00-008` and `P01` NOT executed.
- **GitHub Sync Status:** `PENDING EXTERNAL SYNC` — workspace updated; `P00-DOC-002.patch` validated against `1f47da5ae437115b35c22d79b2bf19d4c67cfcbd` and ready for owner application to `hungnh06tlu-svg/FinPilot@main`.
