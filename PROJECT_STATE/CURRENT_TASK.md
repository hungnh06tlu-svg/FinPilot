# CURRENT TASK — FinPilot

**Active Task ID:** `P01-004`  
**Title:** `P01-004 — Google Identity Services & Separate Drive OAuth`  
**Phase:** `P01 — Project and Storage Foundation`  
**Status:** `PARTIAL — IMPLEMENTATION COMPLETE / EXTERNAL CONFIGURATION PENDING` *(`PATCH GENERATED — SYNC PENDING` beyond verified baseline `3fcec5b1d316f539cdb5c30050a98087a9de2028`; `41/41` tests PASS; `P01-005`–`P01-007` `NOT STARTED`)*  
**Last Updated:** 2026-12-16  

---

## 1. Handoff Context

- Phase `P00` and `P01-001`..`P01-003-FINAL-SYNC` (`3fcec5b1d316f539cdb5c30050a98087a9de2028`) are **`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`**.
- `P01-004` (Owner-authorized, Strict Governance / Minimal Implementation / Evidence-Driven) was executed against verified `GitHub/main` baseline `3fcec5b1d316f539cdb5c30050a98087a9de2028` (parent `f0acb3e72fa1b272a4f49b52c270a6147c1531b5`):
  - **`:application` (`PortModels.kt`):** Backward-compatibly added optional `driveAccountEmail: String? = null` to `AuthSessionSnapshot` and updated `isReadyForDriveIo` so verified email matching via Drive `about.get` works without conflating OpenID `sub` (`AuthenticatedAccount.accountId`) and Drive `permissionId`. `AuthGateway` interface and `FinPilotApplicationApi` remain untouched.
  - **`:infrastructure` (`com.hungnh06tlu.finpilot.infrastructure.auth`):** Implemented `GoogleAuthConfig`, `GoogleIdTokenValidator`, `AuthClientPorts` (`AuthActivityHost`, `DriveAccessTokenProvider`, adapter ports), `AndroidCredentialManagerAdapter` (Credential Manager + `googleid`, zero legacy `GoogleSignIn`), `PlayServicesDriveAuthorizationAdapter` (`AuthorizationClient`, strictly `https://www.googleapis.com/auth/drive.appdata` only), `OkHttpDriveAboutApiClient` (`drive/v3/about` user lookup), `AccountMatchGuard` (verified email comparison blocking Drive I/O and session cache writes on `MISMATCH`/`UNVERIFIED`/`DRIVE_SCOPE_MISSING`/`NOT_SIGNED_IN`, never comparing `sub` to `permissionId`), and `GoogleAuthGateway` (volatile memory-only token lifecycle, zero disk/log token leakage).
  - **Verification:** `compile_applet` PASS, `:app:assembleDebug` PASS, full test run **`41/41 PASS`** (`:domain:test` `9/9`, `:application:test` `13/13`, `:infrastructure:testDebugUnitTest` `13/13`, `:app:testDebugUnitTest` `6/6` including `ArchitectureBoundaryTest` `4/4`), and Gradle `compileClasspath` verified `:domain` (`kotlin-stdlib` only), `:application` (`:domain` only), and `:app` (`:application` only).
- **Composition-Root Boundary Preserved:** `:app` still depends exclusively on `:application` (`ADR-013`–`ADR-015`). Wiring `:infrastructure` implementations into `:app` (or a dedicated composition module) is deferred for explicit owner/ADR approval before UI auth integration (`P04-001`).
- `P01-005`, `P01-006`, and `P01-007` MUST REMAIN **`NOT STARTED`** and MUST NOT start without separate explicit owner authorization.

---

## 2. Unresolved Findings

1. **`FIND-002` (AI Studio Git limitation):** The AI Studio container lacks `.git`/push credentials; `P01-004` changes are exported via `PROJECT_STATE/P01-004.patch` + `PROJECT_STATE/P01-004-SHA256-MANIFEST.txt` (`PATCH GENERATED — SYNC PENDING` beyond `3fcec5b1d316f539cdb5c30050a98087a9de2028`).
2. **External Google Cloud OAuth Configuration Pending (`CONF-006`):** Live end-to-end Google Sign-In and Drive `drive.appdata` consent on physical device/emulator require external Google Cloud Console setup (Android OAuth client for `com.hungnh06tlu.finpilot` + signing SHA-1 and Web application OAuth `serverClientId`). No OAuth client ID was fabricated or hardcoded.
3. **`CONF-004` (Local Cache Evaluation):** Concrete local cache evaluation (`Room` vs `DataStore` vs none) remains `DEFERRED` to `P01-006`.
4. **Container Robolectric `user.home` Note:** Running `:app:testDebugUnitTest` and `:infrastructure:testDebugUnitTest` as `root` requires `JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser"` to locate cached offline Robolectric artifacts.

---

## 3. Next Task (Blocked Until External Sync Verification & Explicit Owner Authorization)
- **`P01-005` — AppDataFolder Client, Manifest & Per-Space Files + Versioning** — `NOT STARTED` (requires GitHub sync of `P01-004` + separate explicit owner authorization; live Drive E2E verification additionally requires external Google Cloud OAuth setup).
