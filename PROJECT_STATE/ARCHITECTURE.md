# SYSTEM ARCHITECTURE — FINAPP

**Document ID:** P00-ARCH  
**Phase:** P00 — Foundation  
**Task:** P00-DOC-001  
**Status:** APPROVED BASELINE (Pending P00-008 Audit)  
**Last Updated:** 2026-12-13  

---

## 1. Architectural Style & Layering

FINAPP follows a strict **4-Layer Clean / Hexagonal Architecture** designed to guarantee **UI Independence**, **Financial Truth Integrity**, and **Zero-Backend Drive Storage**:

```
┌─────────────────────────────────────────────────────────────────────────┐
│                          PRESENTATION LAYER                             │
│   UI Screens, Layouts, Navigation, Themes, Forms, Charts, UI State      │
│   (Replaceable independently without touching Core or Data Schema)      │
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
│  Financial Invariants        │        │  Restore, Optional Local Cache  │
│  (ZERO framework/IO deps)    │        │  (IndexedDB / Android cache)    │
└──────────────────────────────┘        └─────────────────────────────────┘
```

---

## 2. Layer Responsibilities

### 2.1 PRESENTATION
- **Contains:** UI views/composables, pages, layouts, navigation, themes, input forms, charts, and ephemeral view/UI state.
- **Constraints:**
  - Communicates **exclusively** with the Application Layer via the Application API / UI Contract (`Input DTOs` -> `Use Cases` -> `Output DTOs`).
  - **NEVER** directly calls Google Drive API or Google Identity Services low-level storage.
  - **NEVER** independently computes authoritative account balances, cash flow totals, or financial truth.
  - Must be replaceable (e.g., Jetpack Compose redesign or alternative client shell) without rewriting Domain Core, Financial Rules, or persisted JSON schema.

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
  - **ZERO dependencies** on UI frameworks (Android UI, Jetpack Compose, DOM/React), Google APIs, HTTP clients, or storage providers (Drive, SQLite, Room, IndexedDB).
  - Must be executable in fast, pure unit tests with zero Android/network/browser dependencies.

### 2.4 INFRASTRUCTURE
- **Contains:**
  - Google Identity Services adapter (sign-in & account identity verification).
  - Google Drive API adapter (`https://www.googleapis.com/auth/drive.appdata`, `AppDataFolder` file I/O).
  - Drive Repository implementation (manifest + per-Space JSON serialization, schema versioning, serialized write queue, conflict detection).
  - Backup / Restore & external Export / Import adapters.
  - Optional local cache (noted as optional `IndexedDB` cache in the cross-platform governance baseline; on an Android Kotlin target, an equivalent disposable local file/SQLite cache may act as the Infrastructure cache adapter—strictly non-authoritative, never source of truth).
- **Constraints:**
  - Implements Application/Domain interfaces only.
  - Must NOT embed financial business rules (e.g., balance formulas or status transition rules belong in Domain Core).

---

## 3. Dependency Rules (Enforced)

1. `Presentation` -> `Application` (ONLY through stable Application API / DTO contracts).
2. `Application` -> `Domain Core` + `Port Interfaces`.
3. `Domain Core` -> **NO external framework, UI, Google SDK, or storage dependencies**.
4. `Infrastructure` -> `Application` / `Domain Core` (implements port interfaces; dependency inversion).
5. **Prohibited Dependencies:**
   - `Presentation` -> `Domain Core` (direct bypass of Application API is forbidden; see `ADR-013`, `ADR-014`).
   - `Presentation` -> `Infrastructure` / Google Drive API (strictly forbidden; see `ADR-015`).
   - `Domain Core` -> `Presentation` or `Infrastructure` (strictly forbidden; see `ADR-017`).

---

## 4. Excluded Infrastructure (Zero-Backend Mandate)

The following technologies are **strictly excluded** from FINAPP MVP architecture:
- Cloud SQL
- Cloud Firestore
- Firebase Authentication
- Firebase Realtime Database
- Permanent custom backend server
- Any unapproved paid cloud infrastructure

---

## 5. Workspace Alignment Note (Template Conflict)

The current workspace contains a starter Android Gradle project (`/app/build.gradle.kts`) with pre-populated Firebase dependencies (`firebase-bom`, `firebase-ai`, `firebase-appcheck-*`, commented `firebase-firestore`, `firebase-auth`) and Room/Retrofit/Moshi libraries, while the cross-platform governance specification also mentions `IndexedDB` as an optional cache.

- **Governance Resolution:** Firebase, Firestore, and Cloud SQL remain **strictly excluded**. In `P01`, the Infrastructure layer will implement Google Identity Services + Google Drive REST/SDK (`drive.appdata`), and unused Firebase plugins/dependencies in the Android template will be removed/excluded (subject to `P01` repository setup). Any optional local cache on Android is strictly a non-authoritative cache adapter behind the Infrastructure cache interface, functionally equivalent to the optional IndexedDB cache concept.
