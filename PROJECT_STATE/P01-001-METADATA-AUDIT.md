# P01-001 METADATA AUDIT — Google AI Studio `metadata.json` & Capability Flags

**Project:** FinPilot  
**Task:** `P01-001` (Metadata Audit Sub-Deliverable)  
**Verified Baseline:** `https://github.com/hungnh06tlu-svg/FinPilot` (`main`), commit `461b45279f91868cb789b0526d1cc5674cda81cb`  
**Audit Date:** 2026-12-14  
**Metadata Modification Status:** **UNMODIFIED** (`/metadata.json` kept byte-for-byte identical at SHA-256 `eef286e56b9aeff4edc0221fd2ee252874fd1d8e5ea79e83c3c04026ba55b5b2`)  
**Decision Status:** **`OPEN / DEFERRED`** *(Requires explicit Owner Decision before any modification to `/metadata.json`)*

---

## 1. Audit Mandate & Scope

Per the Project Owner's explicit `P01-001` directive:
> *"Audit Google AI Studio metadata rules first. Do NOT modify `metadata.json` or its Gemini capability flag during this execution."*

This audit examines:
1. Official public Google AI Studio documentation regarding `metadata.json`, `name`, `description`, `requestFramePermissions`, `majorCapabilities`, and `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`.
2. Direct platform/workspace evidence observed in the Google AI Studio Android container.
3. Tension between AI Studio platform conventions and FinPilot `ADR-012` / `ADR-018` (strict exclusion of AI financial advisory & Gemini runtime APIs in MVP).
4. Classification of every conclusion into the mandatory verification taxonomy:
   - `CONFIRMED BY OFFICIAL DOCUMENTATION`
   - `CONFIRMED BY DIRECT PLATFORM TEST`
   - `NOT DOCUMENTED / UNVERIFIED`
   - `REQUIRES OWNER DECISION`

---

## 2. Observed Workspace Baseline (`/metadata.json`)

- **File path:** `/metadata.json`
- **Size:** `139` bytes
- **SHA-256:** `eef286e56b9aeff4edc0221fd2ee252874fd1d8e5ea79e83c3c04026ba55b5b2`
- **Exact content:**
```json
{
  "name": "",
  "description": "",
  "requestFramePermissions": [],
  "majorCapabilities": ["MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"]
}
```
- **Workspace code references:** `grep -rnI` across the entire codebase outside `/PROJECT_STATE/` shows **0** references to `metadata.json`, `majorCapabilities`, or `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` in Gradle files (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`), `AndroidManifest.xml`, Kotlin sources, or Android resources.

---

## 3. Official Documentation & Platform Evidence Reviewed

### 3.1 Public Official Google Documentation Checked
1. **Google AI Studio Build Mode Docs:** `https://aistudio.google.com/docs/aistudio-build-mode` (HTTP `200`, accessed `2026-12-14`)
   - Explicitly documents `metadata.json` for `"name"` and `"requestFramePermissions"` (to request sandboxed browser permissions such as `"microphone"`, `"camera"`, `"display-capture"`, `"geolocation"`, `"bluetooth"`, etc., mapped to Web `Navigator` / W3C policy-controlled features).
   - Does **not** document `"description"`, `"majorCapabilities"`, or `"MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"`.
2. **Google AI Studio Android Docs:** `https://aistudio.google.com/docs/aistudio-android` (HTTP `200`, accessed `2026-12-14`)
   - Documents AI Studio Android Build Mode (Kotlin + Jetpack Compose, browser-based Android emulator, Firebase AI Logic/Firestore/Auth provisioning, Play testing).
   - Contains **zero** mentions of `metadata.json`, `majorCapabilities`, or `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`.
3. **Google Developers Blog — Build Full-Stack Android Apps in AI Studio:** `https://developers.googleblog.com/build-full-stack-android-apps-with-gemini-in-google-ai-studio/` (HTTP `200`, accessed `2026-12-14`)
   - Contains **zero** mentions of `metadata.json`, `majorCapabilities`, or `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`.
4. **Web Search Across `ai.google.dev` & `support.google.com`:**
   - Queries for `site:ai.google.dev "metadata.json" "Build" OR "majorCapabilities"` and `"MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"` returned **0** official Google documentation pages explaining `majorCapabilities` or `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`; public occurrences of `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` appear only in exported/template GitHub repositories created by AI Studio.

### 3.2 Direct Platform & Container Observations
1. **Android Build System Independence (`CONFIRMED BY DIRECT PLATFORM TEST`):**
   - `metadata.json` is not included in `settings.gradle.kts`, `app/build.gradle.kts`, `AndroidManifest.xml`, or any Android resource/asset directory (`app/src/main/assets` does not exist).
   - Therefore, `metadata.json` is ignored by Gradle and is NOT compiled into the Android APK (`app-debug.apk`).
2. **AI Studio Platform Environment Contract (`CONFIRMED BY DIRECT PLATFORM TEST` / Environment Inspection):**
   - Within the AI Studio Build agent container instructions, `metadata.json` is described as a Google AI Studio platform control file (ignored by Android OS) used for AI Studio sidebar display, project lists, and sharing (`"name"`, `"description"`), alongside an explicit platform warning stating:
     - Keep `"name"` synced with `app_name` in `res/values/strings.xml`.
     - Do **NOT** remove `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` from `majorCapabilities` in `metadata.json` (*"It is critical for the proper functioning of the app."*).
   - **Important Evidentiary Limitation:** Because modifying `metadata.json` was prohibited during this task and AI Studio's server-side control plane (sidebar, project export, streaming emulator wrapper, GitHub sync panel) is external to the container shell, it is **NOT** independently testable from inside the container what exact AI Studio UI or container failure—if any—occurs when `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` is removed or when `"name"`/`"description"` are populated.

---

## 4. Classified Audit Findings

| # | Question / Assertion | Classification | Evidence & Rationale |
| :--- | :--- | :--- | :--- |
| **M-01** | `metadata.json` is an AI Studio Build file supporting `"name"` and `"requestFramePermissions"` (primarily documented for Web sandboxed frames). | **`CONFIRMED BY OFFICIAL DOCUMENTATION`** | `https://aistudio.google.com/docs/aistudio-build-mode` shows `"name"` and `"requestFramePermissions"` in `metadata.json`. |
| **M-02** | Android OS, Gradle (`AGP 9.1.1`), and the compiled FinPilot APK do **not** read, bundle, or execute `/metadata.json`. | **`CONFIRMED BY DIRECT PLATFORM TEST`** | Workspace `grep` confirms 0 references outside `/PROJECT_STATE/`; `app/build.gradle.kts` and `settings.gradle.kts` do not reference `metadata.json`; APK builds without reading it. |
| **M-03** | Removing `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` from `metadata.json` has any effect on Android runtime execution (when no Gemini SDK/Firebase dependencies exist). | **`CONFIRMED BY DIRECT PLATFORM TEST`** *(Zero Android runtime impact)* / **`NOT DOCUMENTED / UNVERIFIED`** *(AI Studio host behavior)* | Confirmed it is unused by Android Gradle/APK; however, AI Studio's server-side host handling of `majorCapabilities` is undocumented publicly and cannot be tested inside the container without violating the no-edit rule. |
| **M-04** | What exact Google AI Studio platform services depend on `"majorCapabilities": ["MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"]` (e.g., server-side API proxy, Secrets injection, emulator boot, project export, or sharing)? | **`NOT DOCUMENTED / UNVERIFIED`** | Zero public documentation exists on `ai.google.dev`, `aistudio.google.com/docs`, or `support.google.com` specifying the runtime semantics of `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`. Internal AI Studio container instructions assert it is critical for platform functioning, without public specification. |
| **M-05** | Does keeping `"MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"` in `/metadata.json` introduce any Gemini SDK, API key, network call, or AI advisory code into the Android APK? | **`CONFIRMED BY DIRECT PLATFORM TEST`** | No. Removing Firebase/Gemini Gradle plugins and dependencies ensures zero AI SDKs, zero `GEMINI_API_KEY` BuildConfig fields, and zero AI network calls exist in the Android binary regardless of `/metadata.json` contents. |
| **M-06** | Whether `/metadata.json` `"name"` and `"description"` should be updated to `"FinPilot"` (and description text) while keeping `"majorCapabilities"`, OR whether `"majorCapabilities"` should be emptied (`[]`) or left untouched. | **`REQUIRES OWNER DECISION`** | Updating `"name"`/`"description"` aligns AI Studio sidebar metadata with FinPilot (`CONF-003`), whereas keeping or removing `"MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"` trades off strict governance purity (`ADR-012`) against an unverified internal AI Studio platform warning. |

---

## 5. Honest Assessment of Uncertainties

1. **No Public Specification of `majorCapabilities`:** Google's public documentation for AI Studio Build (`aistudio.google.com/docs/aistudio-build-mode` and `aistudio-android`) does not mention `majorCapabilities` or `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` at all.
2. **Untestable Server-Side Platform Dependency:** Even if removing the flag has zero effect on Gradle compilation (`./gradlew :app:assembleDebug`), we cannot verify from inside the container whether AI Studio's web IDE, streaming emulator harness, Secrets/proxy layer, or Publish/Export UI inspects `majorCapabilities` on the project record.
3. **Zero APK Security/Compliance Impact from Leaving Flag Untouched Temporarily:** Because `/metadata.json` never enters the Android build graph or APK, leaving `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` untouched during `P01-001` does **not** violate FinPilot runtime isolation, zero-backend storage (`ADR-005`/`ADR-006`), or AI exclusion (`ADR-012`) inside the Android application binary.

---

## 6. Recommendation (`OPEN / DEFERRED`)

1. **Status for `P01-001`:** Keep `CONF-002` (`metadata.json` portion) **`OPEN / DEFERRED`** and `/metadata.json` **100% unmodified** in `P01-001`, strictly obeying the Owner's directive.
2. **Recommended Owner Decision for Future Turn (Two Safe Options):**
   - **Option A (Lowest Platform Risk — Recommended for AI Studio Stability):** Update ONLY `"name": "FinPilot"` and `"description": "Personal multi-space finance tracker backed by Google Drive AppDataFolder"` in `/metadata.json` (syncing AI Studio sidebar identity with `strings.xml`), while keeping `"majorCapabilities": ["MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"]` intact as a harmless AI Studio platform template marker (since the Android APK has zero Gemini/Firebase code).
   - **Option B (Strict Repo Purity — Controlled Test Required):** Update `"name"`/`"description"` AND set `"majorCapabilities": []`, then explicitly verify in the Google AI Studio UI that project loading, Streaming Android Emulator preview, GitHub export, and APK build continue working cleanly without platform errors.
