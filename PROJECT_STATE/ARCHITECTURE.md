# SYSTEM ARCHITECTURE — FinPilot

**Document ID:** P00-ARCH  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Platform & Architectural Style

- **Development Environment:** Google AI Studio.
- **Output Platform & UI Technology:** **Android application** using **Kotlin + Jetpack Compose** (`ADR-018`).
- **Architectural Pattern:** Strict **4-Layer Clean / Hexagonal Architecture** guaranteeing **UI Independence**, **Financial Truth Integrity**, and **Zero-Backend Drive Storage**:

```
┌─────────────────────────────────────────────────────────────────────────┐
│                          PRESENTATION LAYER                             │
│   Android Jetpack Compose UI, Layouts, Navigation, Themes, Forms,       │
│   Charts, UI State (Replaceable without touching Core or Data Schema)   │
└───────────────────────────────┬─────────────────────────────────────────┘
                                │ calls stable DTOs / Contracts only
                                ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                          APPLICATION LAYER                              │
│   Use Cases, Application Services, Input/Output DTOs,                   │
│   Application API / UI Contract, Validation & Orchestration             │
└──────────────┬────────────────────────────────────────┬─────────────────┘
               │ invokes rules & entities               │ calls port interfaces
               ▼                                        ▼
┌──────────────────────────────┐        ┌─────────────────────────────────┐
│         DOMAIN CORE          │        │      INFRASTRUCTURE LAYER       │
│  Money Model, Transaction    │◄───────│  Google Identity Services,      │
│  Model, Account/Space Rules, │impl.   │  Google Drive API (appdata),    │
│  Balance Calculation,        │ports   │  Drive Repository, Backup/      │
│  Financial Invariants        │        │  Restore, Optional Android      │
│  (ZERO Android/UI/IO deps)   │        │  Non-Authoritative Local Cache  │
└──────────────────────────────┘        └─────────────────────────────────┘
```

---

## 2. Layer Responsibilities

### 2.1 PRESENTATION (Android Jetpack Compose)
- **Contains:** Jetpack Compose UI screens, layouts, navigation, Material 3 themes, input forms, charts, and ephemeral UI state.
- **Constraints:**
  - Communicates **exclusively** with the Application Layer via the Application API / UI Contract (`Input DTOs` -> `Use Cases` -> `Output DTOs`) (`ADR-014`).
  - **NEVER** directly calls Google Drive API or Google Identity Services low-level storage (`ADR-015`).
  - **NEVER** independently computes authoritative account balances, cash flow totals, or financial truth (`ADR-013`).
  - Must be replaceable (Compose redesign or alternative UI shell) without rewriting Domain Core, Financial Rules, or persisted JSON schema (`ADR-016`).

### 2.2 APPLICATION
- **Contains:** Use Cases, Application Services, Input/Output DTOs, Application API / UI Contract, input validation, Space-scope orchestration, write-queue coordination, and mapping between Domain entities and UI DTOs.
- **Constraints:**
  - Coordinates Domain Core and Infrastructure via abstract repository/gateway interfaces (ports).
  - Enforces Space context on every use case invocation.
  - Never exposes raw Drive file structures or Domain mutable internals directly to Presentation.

### 2.3 DOMAIN CORE
- **Contains:**
  - `Money` value model (safe integer arithmetic).
  - `Space`, `Account`, `Category`, `Transaction` entities and value objects.
  - Balance calculation engine (`Opening Balance + Confirmed Income - Confirmed Expense + Transfer In - Transfer Out`).
  - Financial invariants (status transitions `DRAFT` -> `CONFIRMED` -> `VOIDED`, same-Space validation, transfer neutrality, no physical delete of confirmed history).
  - Repository & storage port interfaces (if defined at Domain/Application boundary).
- **Constraints:**
  - **ZERO dependencies** on UI frameworks (Android UI, Jetpack Compose), **Android framework (`android.*`)**, Google APIs, HTTP clients, or storage providers (Drive, SQLite, Room, DataStore) (`ADR-017`).
  - Must be executable in fast, pure JVM unit tests with zero Android/network dependencies.

### 2.4 INFRASTRUCTURE
- **Contains:**
  - Google Identity Services adapter (sign-in & account identity verification).
  - Google Drive API adapter (`https://www.googleapis.com/auth/drive.appdata`, `AppDataFolder` file I/O).
  - Drive Repository implementation (manifest + per-Space JSON serialization, schema versioning, serialized write queue, conflict detection).
  - Backup / Restore & external Export / Import adapters (Android Storage Access Framework).
  - Optional **Android non-authoritative local cache** (strictly disposable cache adapter inside Infrastructure; **never** the source of truth). Note: technical candidates such as `Room` or `DataStore` require explicit evaluation in `P01` and are **not automatically approved**.
- **Constraints:**
  - Implements Application/Domain interfaces only.
  - Must NOT embed financial business rules (e.g., balance formulas or status transition rules belong in Domain Core).

---

## 3. Dependency Rules (Enforced)

1. `Presentation` -> `Application` (ONLY through stable Application API / DTO contracts).
2. `Application` -> `Domain Core` + `Port Interfaces`.
3. `Domain Core` -> **NO UI framework, Android framework, Google SDK, or storage provider dependencies**.
4. `Infrastructure` -> `Application` / `Domain Core` (implements port interfaces; dependency inversion).
5. **Prohibited Dependencies:**
   - `Presentation` -> `Domain Core` (direct bypass of Application API is forbidden; see `ADR-013`, `ADR-014`).
   - `Presentation` -> `Infrastructure` / Google Drive API (strictly forbidden; see `ADR-015`).
   - `Domain Core` -> `Presentation` or `Infrastructure` (strictly forbidden; see `ADR-017`).

---

## 4. Excluded Infrastructure (Zero-Backend Mandate)

The following technologies are **strictly excluded** from FinPilot MVP architecture:
- Cloud SQL
- Cloud Firestore
- Firebase Authentication
- Firebase Realtime Database
- Permanent custom backend server
- Any unapproved paid cloud infrastructure

---

## 5. Workspace Alignment Note (Deferred to `P01`)

The current AI Studio Android starter template (`/app/build.gradle.kts`, `/metadata.json`, `/.env.example`) still contains pre-populated Firebase dependencies (`firebase-bom`, `firebase-ai`, `firebase-appcheck-*`, commented `firebase-firestore`, `firebase-auth`) and template placeholders (`My Application`, `com.example`).

- **Governance Boundary:** Under `P00-DOC-002`, no Gradle files, dependencies, or source files are modified yet. Firebase, Firestore, Cloud SQL, and AI advisory remain **strictly excluded** from FinPilot MVP, and their removal/realignment is queued for `P01-001` subject to owner approval.
