# CURRENT TASK — FinPilot

**Active Task ID:** `P01-002`  
**Title:** `P01-002 — Domain & Application Contracts (UI Contract & DTOs)`  
**Phase:** `P01 — Project and Storage Foundation`  
**Status:** `COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN` *(commit `8b6b3d434592c05c936fad82591293a428ed5e34`, parent `584ca0f71018c7796b424c33aaefbea5352f5236`; closeout doc patch `PATCH GENERATED — SYNC PENDING`; `P01-003` `NOT STARTED`)*  
**Last Updated:** 2026-12-15  

---

## 1. Handoff Context

- Phase `P00` (`P00-DOC-001` through `461b45279f91868cb789b0526d1cc5674cda81cb`) and `P01-001` / `P01-001R2` / `P01-001R3` / `P01-001R3-FINAL` (`737d6ed` -> `7bedb18` -> `d843568` -> `584ca0f71018c7796b424c33aaefbea5352f5236`) are all **`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`** (`CONF-004` `DEFERRED`).
- `P01-002` (Owner-authorized, Core-only) is **`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`** at commit `8b6b3d434592c05c936fad82591293a428ed5e34` (parent `584ca0f71018c7796b424c33aaefbea5352f5236`, `19` changed paths, `119/119` GitHub blobs matched AI Studio workspace `100%`, `21/21` manifest entries verified):
  - **Domain (`:domain`):** Strongly typed, validated, immutable `SpaceId`, `AccountId`, `CategoryId`, `TransactionId`, and `CurrencyCode` (`VND` default, canonical uppercase normalization, zero floating-point math) plus `DomainBaseTypesTest`.
  - **Application (`:application`):** Presentation-safe strongly typed contract identifiers & `SpaceContext` (`SpaceRef`, `AccountRef`, `CategoryRef`, `TransactionRef`, `ContractCurrency`), structured `AppResult`/`AppError` sealed models, immutable Input/Output DTOs (`Collections.unmodifiableList` defensive copies, `Long` integer amounts), `FinPilotApplicationApi` sub-contracts, internal `DomainContractMapper`, and `ApplicationContractsTest`.
  - **Verification Note:** `compile_applet` PASS, `:app:assembleDebug` PASS, full test run `21/21 PASS` (`:domain:test` `6/6`, `:application:test` `8/8`, `:infrastructure:testDebugUnitTest` `1/1`, `:app:testDebugUnitTest` `6/6`), and Gradle `compileClasspath` isolation were reported by AI Studio in `P01-002-EXECUTION-REPORT.md` / `EVID-P01-002` and were NOT independently re-executed during this documentation-only GitHub sync reconciliation.
- `P01-003` MUST REMAIN **`NOT STARTED`** and MUST NOT start without separate explicit owner authorization.

---

## 2. Unresolved Findings

1. **`FIND-002` (GitHub Sync Status):** `P01-002` implementation and artifacts are **`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`** at `8b6b3d434592c05c936fad82591293a428ed5e34`. Because AI Studio lacks `.git`/push credentials, the `P01-002-FINAL-SYNC-RECONCILIATION` closeout update (`4` `/PROJECT_STATE/` docs) is exported as `PATCH GENERATED — SYNC PENDING` beyond `8b6b3d4`.
2. **`CONF-004` (Local Cache Evaluation):** Non-authoritative local cache (`Room` vs `DataStore` vs none) remains deferred to `P01-003` / `P01-006`.
3. **Container Robolectric `user.home` Note:** Running `:app:testDebugUnitTest` as `uid=0(root)` requires `JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser"` to locate cached offline Robolectric artifacts.

---

## 3. Next Task (Blocked Until Explicit Owner Authorization)
- **`P01-003` — Repository Interfaces & Space Isolation Guard** — `NOT STARTED` (awaiting separate owner authorization).
