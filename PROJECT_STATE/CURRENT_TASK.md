# CURRENT TASK — FinPilot

**Active Next Task ID:** `P01-001`  
**Title:** `P01-001 — Repository & 4-Layer Module Foundation (Template Cleanup)`  
**Phase:** `P01 — Project and Storage Foundation`  
**Status:** `READY / UNLOCKED` *(Gate `P00-008` `COMPLETE & APPROVED`; `P00-008R2` `SYNCED & VERIFIED ON GITHUB/MAIN` at `e997620`; `P01-001` `NOT STARTED` — requires separate explicit owner authorization)*  
**Last Updated:** 2026-12-14  

---

## 1. Handoff Context (Phase `P00` Closed)

- `P00-DOC-001` & `GOV-REPO-002` established the initial 17 `/PROJECT_STATE/` governance documents and audited the canonical repository `https://github.com/hungnh06tlu-svg/FinPilot` (`main`).
- `P00-DOC-002` reconciled canonical **FinPilot** identity, `finpilot.*.v1` schemas, Google AI Studio + Android (`Kotlin + Jetpack Compose`) platform (`ADR-018`), and Android non-authoritative local cache; synchronized to `GitHub/main` at commit `8381cfe0469ca6e8743e425e49ed04d58a77e293` (`2026-12-14T07:04:30Z`).
- `P00-008` independently audited all 13 mandatory governance domains (`13/13 PASS`, `0` CRITICAL/HIGH findings, `GO` recommendation); synchronized to `GitHub/main` at commit `82bc3edd108748f37904d9e4ba318fdcdfd67b44` (`2026-12-14T08:21:55Z`).
- `P00-008R1` independently verified all 3 `P00-008` audit artifacts directly against `GitHub/main` (`3/3 VERIFIED`); synchronized to `GitHub/main` at commit `1aa21f947cb1d41f3837d562579c5725cc3855d5` (`2026-12-14T08:49:29Z`).
- `P00-008R2` closed `P00-008` as **`COMPLETE & APPROVED`**, marked Phase `P00` **`COMPLETE`**, resolved `FIND-001`, recorded `FIND-002` & `FIND-003`, and was **`SYNCED & VERIFIED ON GITHUB/MAIN`** at commit `e997620c72bf17d4589ebf7a149f07f16a0b55d6` (`2026-12-14T09:20:20Z`).
- **`P00-008R3` (Current Post-Sync Reconciliation):** Reconciled current-state workspace governance documents against `GitHub/main` HEAD `e997620c72bf17d4589ebf7a149f07f16a0b55d6` while preserving all `P00-008R2` historical artifacts. **`P01-001` remains `READY / UNLOCKED` (`NOT STARTED`)** and requires separate explicit owner authorization before implementation begins.

---

## 2. P01-001 — Repository & 4-Layer Module Foundation Specification (`READY / UNLOCKED`)

### 2.1 Prerequisites & Governance Controls
- `P00-008`: **`COMPLETE & APPROVED`** (verified at `82bc3edd108748f37904d9e4ba318fdcdfd67b44` & `1aa21f947cb1d41f3837d562579c5725cc3855d5`; `P00-008R2` closure `SYNCED & VERIFIED ON GITHUB/MAIN` at `e997620c72bf17d4589ebf7a149f07f16a0b55d6`).
- **`FIND-002` Sync Discipline:** Because the AI Studio container lacks `.git`, `origin` remote, and GitHub push credentials, `P00-008R3` and every subsequent `P01+` task MUST export a verified unified patch + SHA-256 manifest against live `GitHub/main` HEAD and wait for external sync verification before claiming remote synchronization.
- **Authorization Gate:** `P01-001` implementation MUST NOT start without separate explicit owner authorization.

### 2.2 Authorized Scope for `P01-001` (When Explicitly Started)
1. **Resolve `FIND-003` Template Baseline Conflicts (`CONF-001`–`CONF-004`):**
   - `CONF-001`: Clean up / exclude template Firebase & AI dependencies (`firebase-bom`, `firebase-ai`, `firebase-appcheck-*`, commented `firebase-firestore`/`firebase-auth`, `google-services` plugin) in `/app/build.gradle.kts` per `ADR-006` and `ADR-012` (subject to owner-approved build rules).
   - `CONF-002`: Clean up / align `/.env.example` (`GEMINI_API_KEY`) and evaluate `/metadata.json` (`MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` platform rule vs MVP AI exclusion) with explicit owner confirmation.
   - `CONF-003`: Reconcile product identity to **FinPilot** across `app/src/main/res/values/strings.xml`, `settings.gradle.kts`, `metadata.json` (`name`/`description`), and set a unique `applicationId` while keeping `namespace` / `debug.keystore*` / signingConfigs intact.
   - `CONF-004`: Evaluate optional Android non-authoritative local cache options (`Room` vs `DataStore` vs none) without pre-approval and without violating Drive `AppDataFolder` as sole source of truth (`ADR-009`, `ADR-018`).
2. **Establish 4-Layer Architecture Skeleton (`ADR-013`–`ADR-018`):**
   - Structure `domain` (pure Kotlin, zero `android.*` / UI / Google / storage imports), `application`, `infrastructure`, and `presentation` (Jetpack Compose) modules/packages with enforceable dependency boundaries.
   - Add architecture/package-boundary verification checks (`P01-007` foundation) and keep `P01` strictly inside **Core + Config/Infra Foundation** (no feature UI screens from `P04`/`P05`).

### 2.3 Strict Boundaries for `P01-001`
- Do NOT alter `FINANCIAL_RULES.md` or Space Isolation invariants (`PERSONAL`, `FAMILY`, `BUSINESS`, `OTHER`).
- Do NOT introduce Cloud SQL, Firestore, Firebase Auth, Firebase RTDB, permanent backend servers, or AI financial advisory features.
- Do NOT implement `P04`/`P05` feature UI before `P01`–`P03` Core contracts and tests are complete.
- Do NOT modify `debug.keystore`, `debug.keystore.base64`, or `signingConfigs` in `/app/build.gradle.kts`.

### 2.4 `P01-001` Acceptance Criteria (Future Execution Gate)
`P01-001` may ONLY be marked `COMPLETE` when:
1. Template identity (`FinPilot`), `CONF-001`–`CONF-004` resolutions, and the 4-layer package/module structure compile cleanly (`compile_applet` / Gradle verification logged).
2. Domain layer has zero `android.*`, `androidx.*`, `com.google.*`, UI, or storage provider dependencies (`ADR-017`).
3. A verified patch + SHA-256 manifest (per `FIND-002`) and full 10-section `AI_GOVERNANCE.md` report with evidence are recorded in `EVIDENCE_INDEX.md`, `TASK_REGISTRY.md`, `MASTER_STATE.md`, `CHANGELOG.md`, and `CURRENT_TASK.md`.
