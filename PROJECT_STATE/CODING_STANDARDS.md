# CODING STANDARDS — FinPilot

**Document ID:** P00-CODING  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Module / Package Boundary Enforcement

The codebase MUST mirror the 4-layer architecture (`ARCHITECTURE.md` and `ADR-013`–`ADR-017`):

1. **`domain` (Domain Core):**
   - Pure Kotlin (no `android.*`, `androidx.*`, `com.google.*`, `java.io`/Drive/Room/UI imports).
   - Contains `Money`, `Space`, `Account`, `Category`, `Transaction`, `BalanceCalculator`, `FinancialInvariants`, and Domain errors.
2. **`application` (Application Layer):**
   - Depends ONLY on `domain` and pure port interfaces (`DriveRepository`, `AuthGateway`, `BackupGateway`, `Clock`, `IdGenerator`).
   - Defines Input DTOs, Output DTOs, Use Cases, Application Services, Application API / UI Contract, and write-queue orchestration.
   - NO UI framework imports (`androidx.compose.*`, `android.view.*`) and NO Google Drive SDK imports.
3. **`infrastructure` (Infrastructure Layer):**
   - Implements Application/Domain ports: Google Identity Services, Google Drive REST/API (`drive.appdata`), JSON serialization + schema migration, serialized write queue, conflict detector, backup/export adapters, and optional **Android non-authoritative local cache** (`Room` or `DataStore` are technical options to evaluate in `P01`, not pre-approved).
   - Must NOT contain business rules or balance formulas.
4. **`presentation` (Presentation Layer):**
   - Jetpack Compose UI, ViewModels, Navigation, Material 3 Theme, charts, input formatting.
   - Depends ONLY on the `application` UI Contract / Use Cases / Input-Output DTOs.
   - **NEVER** imports `domain` financial calculators directly for authoritative truth (`ADR-013`), **NEVER** imports Google Drive API (`ADR-015`).

---

## 2. Financial & Data Integrity Rules in Code

1. **Integer Money Only:**
   - Represent amounts as `@JvmInline value class Money(val amount: Long)` (or immutable `Long`-backed value type).
   - **Prohibited:** `Float`, `Double`, `BigDecimal` floating conversions, or `Double` JSON parsing for money fields.
   - Use checked arithmetic (`addExact`, `subtractExact`) and reject negative/zero transaction amounts (`amount <= 0`).
2. **Space Scoping Everywhere:**
   - Every Use Case, Repository method, DTO, and Report query touching Space data MUST take an explicit `spaceId` (never implicit global state inside Domain/Infrastructure).
3. **Immutability & Sealed Outcomes:**
   - Use immutable `data class` DTOs and Domain entities.
   - Use `sealed interface` / `sealed class` for Use Case results, Sync Conflict states, and UI states (`Loading`, `Success`, `Conflict`, `Error`).
4. **No Physical Delete of Confirmed Transactions:**
   - Expose `voidTransaction(...)` / `reverseTransaction(...)` in Application API; prohibit `deleteTransaction(...)` for `CONFIRMED` records.

---

## 3. Error Handling & Reliability

1. **No Silent Mock Fallbacks:** Never replace failed Drive sync, auth mismatch, or validation failures with fake/mock data.
2. **Preserve Coroutine Cancellation:** Always rethrow `CancellationException` before handling general `Exception`.
3. **Structured Error Mapping:** Map Infrastructure/Drive exceptions (e.g., `AccountMismatch`, `DriveScopeMissing`, `SyncConflict`, `QuotaExceeded`, `SchemaVersionTooNew`, `NetworkUnavailable`) into explicit Application errors before reaching Presentation.
4. **No Hardcoded Secrets:** Never hardcode OAuth client secrets or API keys in source code.

---

## 4. Testing Standards

1. **Domain Core (`P02`, `P03`):**
   - 100% pure JVM unit tests (JUnit) covering `Money` overflow, balance formula, opening balance exclusion from income, `DRAFT`/`CONFIRMED`/`VOIDED` transitions, same-Space transfer neutrality, cross-Space rejection, and void/reversal preservation.
2. **Application Layer:**
   - Unit tests using in-memory/fake repository ports verifying DTO mapping, Space isolation, write-queue serialization, conflict propagation, and idempotent retries.
3. **Infrastructure Layer:**
   - Contract tests for JSON schema serialization/deserialization (`schemaVersion`), checksum verification, forward migration, conflict detection, and Drive retry/backoff logic.
4. **Presentation Layer (`P04`, `P05`):**
   - UI tests against mocked/fake Application API contracts, verifying UI never computes balances or calls Drive directly.

---

## 5. Clean-Up Alignment Note (For `P01`)

The pre-existing AI Studio Android template (`/app/build.gradle.kts`, `/app/src/main/java/com/example/MainActivity.kt`, `.env.example`, `metadata.json`) contains placeholder names (`My Application`) and excluded Firebase/AI dependencies. Only after `P00-008` approval, `P01` will align naming to `FinPilot`, evaluate cleanups for excluded dependencies, and establish the 4-layer package/module structure without violating any `P00` decision.
