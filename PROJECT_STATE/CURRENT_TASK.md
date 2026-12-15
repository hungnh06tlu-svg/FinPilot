# CURRENT TASK — FinPilot

**Active Task ID:** `P01-001`  
**Title:** `P01-001 — Repository & 4-Layer Module Foundation (Template Cleanup)`  
**Phase:** `P01 — Project and Storage Foundation`  
**Status:** `PARTIAL` *(`PATCH GENERATED — SYNC PENDING` beyond `GitHub/main` `461b45279f91868cb789b0526d1cc5674cda81cb`; Android code/4-layer skeleton implemented & verified; `/metadata.json` decision `OPEN / DEFERRED` per owner instruction)*  
**Last Updated:** 2026-12-14  

---

## 1. Handoff Context

- Phase `P00` (`P00-DOC-001` through `P00-008R3R1` closeout) is `COMPLETE` and `SYNCED & VERIFIED ON GITHUB/MAIN` at baseline commit `461b45279f91868cb789b0526d1cc5674cda81cb` (`2026-12-14T16:13:07Z`, `84/84` blobs matched AI Studio workspace prior to `P01-001`).
- Under explicit Owner authorization for `P01-001` ONLY (with instruction to audit `metadata.json` without modifying `/metadata.json` or its `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` flag):
  - `PROJECT_STATE/P01-001-METADATA-AUDIT.md` completed (`OPEN / DEFERRED`).
  - Android identity aligned to **FinPilot** (`com.hungnh06tlu.finpilot`), Firebase/Google Services/Secrets dependencies & `.env.example` `GEMINI_API_KEY` instructions removed, and 4 Gradle modules (`:domain`, `:application`, `:infrastructure`, `:app`) built & tested cleanly.
  - `P01-002` remains **`NOT STARTED`** and MUST NOT start without separate explicit owner authorization.

---

## 2. P01-001 — Execution Status & Remaining Gates

### 2.1 Completed in `P01-001` (`PATCH GENERATED — SYNC PENDING`)
1. **`CONF-001` Resolved:** Removed `firebase-bom`, `firebase-ai`, `firebase-appcheck-*`, `google-services` plugin, `secrets` plugin, `googleServices.missing.passthrough`, and commented Firebase placeholders from Gradle/TOML/properties.
2. **`CONF-002` Split:** Removed `GEMINI_API_KEY` template instructions from `/.env.example`. Audited `/metadata.json` in `PROJECT_STATE/P01-001-METADATA-AUDIT.md` without modifying `/metadata.json` (`OPEN / DEFERRED`).
3. **`CONF-003` Split:** Updated `settings.gradle.kts` (`FinPilot`), `strings.xml` (`FinPilot`), `themes.xml` (`Theme.FinPilot`), `AndroidManifest.xml`, `app/build.gradle.kts` (`namespace`/`applicationId = "com.hungnh06tlu.finpilot"`), and moved source packages to `com.hungnh06tlu.finpilot`. `metadata.json` `"name"` / `"description"` remain `OPEN / DEFERRED`.
4. **`CONF-004` Evaluated & Unimplemented:** Evaluated `Room`, `DataStore`, and no local cache against `ADR-009` and `ADR-018`; removed unused `androidx.room.*` / KSP `room-compiler` from `:app`; left cache choice unimplemented until explicitly approved.
5. **4-Layer Gradle Module Skeleton (`ADR-013`–`ADR-018`):** Created `:domain` (pure Kotlin JVM), `:application` (pure Kotlin JVM -> `:domain`), `:infrastructure` (Android library -> `:application`, `:domain`), and `:app` (`presentation` -> `:application` only), verified by `compile_applet` and `9/9` unit/boundary/Robolectric tests.

### 2.2 Remaining Gates Before `P01-001` May Be Marked `COMPLETE`
1. **Owner Decision on `/metadata.json` (`OPEN / DEFERRED`):** Decide whether to populate `"name"`/`"description"` and keep or remove `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` (see `PROJECT_STATE/P01-001-METADATA-AUDIT.md`).
2. **External GitHub Synchronization (`FIND-002`):** Apply `PROJECT_STATE/P01-001.patch` to `GitHub/main` (`461b45279f91868cb789b0526d1cc5674cda81cb`) and verify live remote sync.

### 2.3 Strict Boundaries Preserved
- `/metadata.json`, `debug.keystore`, `debug.keystore.base64`, `signingConfigs`, `FINANCIAL_RULES.md`, Space Isolation invariants, and historical `P00` artifacts remain completely unmodified.
- Zero `P01-002`–`P01-006` contracts/Drive/OAuth logic, zero `P02`/`P03` financial math, and zero `P04`/`P05` feature UI added.

---

## 3. Next Task (Blocked Until `P01-001` Closure & Explicit Owner Authorization)
- **`P01-002` — Domain & Application Contracts (UI Contract & DTOs)** — `NOT STARTED`.
