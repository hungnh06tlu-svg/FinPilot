# AI GOVERNANCE — FinPilot

**Document ID:** P00-AI-GOV  
**Phase:** P00 — Foundation  
**Task:** P00-008R2 (Governance Closure & State Reconciliation)  
**Status:** APPROVED BASELINE (`P00-008` `COMPLETE & APPROVED`)  
**Last Updated:** 2026-12-14  

---

## 1. Mandatory Protocol — Before Each Task

Before starting ANY task in FinPilot, the executing AI agent MUST perform all 6 steps in order:

1. **Read `MASTER_STATE.md`** to verify current phase, completed milestones, and active blockers.
2. **Read `CURRENT_TASK.md`** to confirm the assigned task ID and boundaries.
3. **Read relevant architecture and financial rules** (`ARCHITECTURE.md`, `ARCHITECTURE_DECISION_LOG.md`, `FINANCIAL_RULES.md`, `DATA_STORAGE_CONTRACT.md`, `DRIVE_SYNC_RULES.md`).
4. **Inspect repository and canonical `GitHub/main` (`hungnh06tlu-svg/FinPilot`) when accessible** (check workspace files, build configs, and `git status` / remote state — never assume repository state).
5. **Compare documentation, implementation, and executable evidence** (verify whether prior claims match actual files and test outputs).
6. **Confirm task scope and acceptance criteria** from `TASK_REGISTRY.md` and `DETAILED_PLAN.md`.

---

## 2. Mandatory Rules — During Each Task

During execution of any task, the AI agent MUST strictly obey:

1. **Follow approved scope:** Implement ONLY what is authorized by `CURRENT_TASK.md`.
2. **Do not silently change architecture:** Any deviation from the 4-layer boundary or `ADR-013`–`ADR-017` requires an explicit ADR proposal and user approval.
3. **Do not alter financial rules without approval:** Integer arithmetic, `VND` default, `DRAFT`/`CONFIRMED`/`VOIDED` lifecycle, balance formula, and void/reversal immutability are locked unless explicitly amended.
4. **Do not bypass Space Isolation:** Every record, transfer, report, and query MUST remain strictly scoped to one `spaceId`.
5. **Do not add paid services without approval:** Cloud SQL, Firestore, Firebase Auth, Firebase RTDB, backend servers, and paid APIs remain prohibited.
6. **Record out-of-scope findings without implementing them:** If a bug, conflict, or enhancement outside task scope is discovered, log it in `MASTER_STATE.md` / `EVIDENCE_INDEX.md` / final report without modifying out-of-scope code.

---

## 3. Mandatory Report Format — After Each Task

Every task completion report MUST include all 10 sections with factual, verifiable content:

1. **Scope** — Exact task ID and authorized boundaries.
2. **Audit** — Pre-task inspection findings and documentation-vs-code comparison.
3. **Implementation** — Concrete work completed within scope.
4. **Tests** — Actual tests run and exact results (or explicit statement if no executable tests apply, e.g., doc-only tasks).
5. **Regression** — Checks confirming no unintended regressions or unauthorized edits.
6. **Final Status** — One of `COMPLETE`, `PARTIAL`, `BLOCKED`, `NOT STARTED`.
7. **Changed Files** — Exact list of created/modified/deleted files.
8. **Evidence** — Verifiable tool outputs, file hashes/paths, test logs, or command outputs.
9. **Unresolved Findings** — Open conflicts, risks, or out-of-scope discoveries.
10. **Next Task** — Exact next authorized task from `TASK_REGISTRY.md`.

---

## 4. Evidence & Integrity Gate

- **No task may be marked `COMPLETE` without verifiable evidence.**
- Never claim `GitHub/main` synchronization, test passes, or builds without directly observing command output in the current session.
- Never mark `P00-008` or `P00` `COMPLETE` prematurely; `P00-008` requires its own dedicated audit execution and approval.

---

## 5. Mandatory GitHub Synchronization & Handoff Workflow

> **Mandatory Rule:** `GitHub/main is the canonical repository truth. A workspace report or generated patch is not proof of synchronization. No task is SYNCED until the live GitHub commit and changed paths have been independently verified.`

Every future AI agent MUST follow these steps in order:

1. **Establish repository truth:** Inspect live `GitHub/main`, current commit SHA, parent, and working tree when accessible. Never assume the AI Studio workspace equals GitHub.
2. **Read project state:** Read `MASTER_STATE.md`, `CURRENT_TASK.md`, `EVIDENCE_INDEX.md`, `TASK_REGISTRY.md`, and relevant architecture/financial rules.
3. **Authorize narrow scope:** Identify exact task ID, permitted files, exclusions, acceptance criteria, and owner authorization. Do not start the next task without explicit authorization when required.
4. **Inspect before editing:** Compare workspace with the GitHub baseline. Record missing files and mismatches. Never overwrite newer GitHub content with stale workspace content.
5. **Implement minimally:** Modify only authorized files. Do not mix unrelated fixes. Preserve historical evidence and frozen architecture.
6. **Validate:** Run only applicable tests. For documentation-only tasks, verify diff, paths, patch applicability, hashes, and preservation; do not claim builds/tests that were not run.
7. **Generate synchronization artifacts:** Create an exact unified patch, SHA-256 manifest, report, and evidence. Clearly distinguish `PATCH GENERATED — SYNC PENDING` from `SYNCED & VERIFIED`.
8. **External synchronization:** If AI Studio lacks `.git`, remote, or credentials, provide exact commands for applying the patch to the verified parent. Never claim AI Studio pushed.
9. **Verify GitHub after sync:** Inspect live `main`, commit parent, changed paths, file presence, and content/hashes. Confirm only authorized paths changed.
10. **Reconcile and close:** Update authoritative current-state documents only after verification. Preserve pre-sync historical snapshots. Stop if any mismatch remains.
11. **Handoff:** Record current commit, completed task, unresolved findings, next task, authorization gate, and exact files future agents must read.
