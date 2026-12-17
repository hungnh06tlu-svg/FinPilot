# CURRENT TASK — FinPilot

**Active Task ID:** `P01-004R2` *(remediating `P01-004`)*  
**Title:** `P01-004R2 — Google ID Token Security Remediation`  
**Phase:** `P01 — Project and Storage Foundation`  
**Status:** `REMEDIATION IMPLEMENTED — PENDING VERIFICATION` *(`P01-004` `381eb0c` & `P01-004R1` `161885e9` synced on `GitHub/main`; `P01-004R2` `PATCH GENERATED — SYNC PENDING` beyond verified baseline `161885e9af029f6294e3ecebc64f47a2c3beac44`; `48/48` tests PASS; `P01-005`–`P01-007` `NOT STARTED / LOCKED`)*  
**Last Updated:** 2026-12-16  

---

## 1. Handoff Context

- Phase `P00` and `P01-001`..`P01-003-FINAL-SYNC` (`3fcec5b1d316f539cdb5c30050a98087a9de2028`) are **`COMPLETE — SYNCED & VERIFIED ON GITHUB/MAIN`**.
- `P01-004` (`381eb0c1aacf38c96abf57ad7a2bc2bd52638901`) was audited under `P01-004R1` (`161885e9af029f6294e3ecebc64f47a2c3beac44`) with `FAIL — SECURITY FINDINGS` due to missing ID token RS256 cryptographic signature verification (`FIND-SEC-001`), missing cryptographic rejection tests (`FIND-SEC-002`), incomplete algorithm/claims/HTTPS checks (`FIND-SEC-003`), `signOut()` error swallowing (`FIND-AUTH-001`), and stale `P01-004` pending-sync docs (`FIND-SYNC-001`).
- **`P01-004R2` Remediation Implemented (against verified `GitHub/main` baseline `161885e9af029f6294e3ecebc64f47a2c3beac44`):**
  - Added `com.nimbusds:nimbus-jose-jwt:10.11.1` (Apache 2.0, zero runtime transitives) strictly to `:infrastructure`.
  - Implemented `OkHttpGoogleJwksProvider` pinned to `https://www.googleapis.com/oauth2/v3/certs` with disabled HTTP/SSL redirects, bounded timeouts, single-flight concurrency coalescing, HTTP `Cache-Control`/`Expires`/`ETag`/`Last-Modified`/`304` support, unknown-`kid` key rotation refresh + rate bounds, duplicate/ambiguous `kid` rejection, unsuitable RSA key rejection (`>= 2048`-bit, `use=sig`, `alg=RS256`, `verify`), and strict fail-closed behavior.
  - Updated `GoogleIdTokenValidator` to pin `alg == RS256`, require non-blank `kid`, reject inline `jwk`/`jku`/`x5u` and `crit` headers, verify `RS256` signature via `RSASSAVerifier` BEFORE reading/trusting any claims, and enforce `iss`, `aud` (+ `azp`), `exp`, `iat`, optional `nbf`, `sub`, `nonce`, and `email`/`email_verified`.
  - Enforced strict HTTPS + `www.googleapis.com` + path/port validation on `GoogleAuthConfig.driveAboutEndpointUrl`, `GoogleAuthConfig.jwksEndpointUrl`, and `OkHttpDriveAboutApiClient` (with redirects disabled).
  - Updated `GoogleAuthGateway.signOut()` (`FIND-AUTH-001`) to wipe volatile state unconditionally while returning `AppResult.Failure` (`CREDENTIAL_CLEAR_FAILED`) when Credential Manager session clearing fails.
  - Replaced fake-signature tests with genuine RSA-2048 RS256 cryptographic and negative security tests: **`48/48` tests PASS** (`:domain:test` `9/9`, `:application:test` `13/13`, `:infrastructure:testDebugUnitTest` `20/20`, `:app:testDebugUnitTest` `6/6`), `compile_applet` PASS, `:app:assembleDebug` PASS.
- `P01-005`, `P01-006`, and `P01-007` MUST REMAIN **`NOT STARTED / LOCKED`**.

---

## 2. Unresolved Findings

1. **`FIND-SYNC-001` (GitHub Sync Status):** `P01-004` (`381eb0c`) and `P01-004R1` (`161885e9`) are verified on `GitHub/main`, and this document updates `P01-004` status accordingly; however `P01-004R2` itself is `PATCH GENERATED — SYNC PENDING` beyond `161885e9` because AI Studio lacks `.git`/push credentials (`FIND-002`). Full closeout awaits GitHub push + post-sync verification.
2. **`FIND-ARCH-001` (Owner Decision Pending):** `:app` remains decoupled from `:infrastructure` (`ADR-013`–`ADR-015`); composition-root wiring awaits an explicit owner/ADR decision.
3. **`FIND-EXT-001` (External Google Cloud OAuth Setup Pending):** Live Play Services `CredentialManager`, `AuthorizationClient`, and Drive `about.get` E2E verification await Google Cloud OAuth Client ID / SHA-1 setup and interactive device runtime.
4. **`CONF-004` (Local Cache Evaluation):** Concrete local cache evaluation (`Room` vs `DataStore` vs none) remains `DEFERRED` to `P01-006`.

---

## 3. Next Task (Blocked Until External Sync, Verification & Explicit Owner Authorization)
- **`P01-004` Post-Sync & Verification Closeout:** Sync `PROJECT_STATE/P01-004R2.patch` onto `161885e9af029f6294e3ecebc64f47a2c3beac44` and verify `P01-004R2` on `GitHub/main`.
- **`P01-005` — AppDataFolder Client, Manifest & Per-Space Files + Versioning** — **`NOT STARTED / LOCKED`**.
