# CURRENT TASK — FinPilot

**Active Task ID:** `P01-002`  
**Title:** `P01-002 — Domain & Application Contracts (UI Contract & DTOs)`  
**Phase:** `P01 — Project and Storage Foundation`  
**Status:** `COMPLETE — PATCH GENERATED / SYNC PENDING` *(executed cleanly from verified baseline `584ca0f71018c7796b424c33aaefbea5352f5236`; `21/21` tests PASS; `P01-003` `NOT STARTED`)*  
**Last Updated:** 2026-12-15  

---

## 1. Handoff Context

- Phase `P00` (`P00-DOC-001` through `461b45279f91868cb789b0526d1cc5674cda81cb`) and `P01-001` / `P01-001R2` / `P01-001R3` / `P01-001R3-FINAL` (`737d6ed` -> `7bedb18` -> `d843568` -> `584ca0f71018c7796b424c33aaefbea5352f5236`) are all **`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`** (`CONF-004` `DEFERRED`).
- `P01-002` (Owner-authorized, Core-only) was executed against verified `GitHub/main` baseline `584ca0f71018c7796b424c33aaefbea5352f5236`:
  - **Domain (`:domain`):** Added strongly typed, validated, immutable `SpaceId`, `AccountId`, `CategoryId`, `TransactionId`, and `CurrencyCode` (`VND` default, canonical uppercase normalization, zero floating-point math) plus `DomainBaseTypesTest` (`5/5 PASS`).
  - **Application (`:application`):** Added Presentation-safe strongly typed contract identifiers & `SpaceContext` (`SpaceRef`, `AccountRef`, `CategoryRef`, `TransactionRef`, `ContractCurrency`), structured `AppResult`/`AppError` sealed models, immutable Input/Output DTOs (`Collections.unmodifiableList` defensive copies, `Long` integer amounts), `FinPilotApplicationApi` sub-contracts, internal `DomainContractMapper`, and `ApplicationContractsTest` (`7/7 PASS`).
  - **Verification:** `compile_applet` PASS, `:app:assembleDebug` PASS, full test run `21/21 PASS` (`:domain:test` `6/6`, `:application:test` `8/8`, `:infrastructure:testDebugUnitTest` `1/1`, `:app:testDebugUnitTest` `6/6`), and Gradle `compileClasspath` confirmed `:domain` (`kotlin-stdlib` only), `:application` (`:domain` only), and `:app` (`:application` only).
- `P01-003` MUST REMAIN **`NOT STARTED`** and MUST NOT start without separate explicit owner authorization.

---

## 2. Unresolved Findings

1. **`FIND-002` (GitHub Sync Pending for `P01-002`):** AI Studio container lacks `.git`/push credentials; `PROJECT_STATE/P01-002.patch` + `PROJECT_STATE/P01-002-SHA256-MANIFEST.txt` are generated against `584ca0f71018c7796b424c33aaefbea5352f5236` (`PATCH GENERATED — SYNC PENDING`).
2. **`CONF-004` (Local Cache Evaluation):** Non-authoritative local cache (`Room` vs `DataStore` vs none) remains deferred to `P01-003` / `P01-006`.
3. **Container Robolectric `user.home` Note:** Running `:app:testDebugUnitTest` as `uid=0(root)` requires `JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser"` to locate cached offline Robolectric artifacts.

---

## 3. Next Task (Blocked Until Explicit Owner Authorization)
- **`P01-003` — Repository Interfaces & Space Isolation Guard** — `NOT STARTED` (awaiting separate owner authorization).
