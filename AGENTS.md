# Repository instructions

## Secret-handling rules

- Never commit API tokens, passwords, private keys, signing credentials, or production configuration values.
- Never read, print, log, document, or expose secret values.
- Never include real secrets in tests, examples, screenshots, comments, prompts, or generated files.
- Use placeholders in committed configuration examples.
- Before committing changes, inspect all staged files for credentials and tokens.
- Production credentials must be supplied through local Gradle properties or CI secrets.

## Understand before editing

- Read relevant code and tests; trace the real execution/data flow and important callers.
- Prefer shared root-cause fixes over individual symptom patches.
- Smallest correct diff wins only after understanding the affected flow.
- Reuse repository patterns; do not add speculative abstractions, dependencies, infrastructure, or boilerplate.

### Subsystem documentation

Read the relevant documentation before changing a subsystem:

- `docs/location/` for location/GPS changes;
- `docs/compass/` for compass/sensor changes;
- `docs/architecture/phone-app-structure.md` for phone app UI structure, splitting files and naming;
- relevant files under `docs/architecture/` for navigation, recording/GPX, elevation, transfer, and architectural-flow changes; and
- `docs/performance-benchmarking.md` for performance work.

Update the corresponding documentation in the same PR when architecture boundaries, major flows, protocol responsibilities, thresholds, or documented hardware behavior change.

## Behavior preservation

Preserve validated product behavior during refactoring, simplification, optimization, dependency changes, and maintenance work; do not change it merely to satisfy formatting, static analysis, complexity, or code-size metrics. Minimal or smaller code is subordinate to validated behavior, hardware requirements, and documented subsystem contracts. Preserve:

- recording/GPX, GPS/location continuity, sparse cadence, pause/resume, activity timing, distance, and sensor-source separation;
- track smoothing and turn/switchback/detour safety, elevation/barometer fusion, map/navigation safety, and hardware calibration, heuristics, and thresholds.

When a task intentionally changes behavior, add or update focused regression coverage.

For lint fixes on validated behavior, prefer this order:

1. formatting-only changes;
2. extraction of pure/mechanical helpers;
3. small immutable input/context data classes; then
4. narrow, documented function/class-level suppressions when further refactoring would make validated orchestration riskier or less clear. A new suppression of a ratcheted complexity rule (see "File size and complexity limits") must be offset by removing one elsewhere in the same change.

Never change algorithms, constants, thresholds, state transitions, or safety checks merely to satisfy lint. Do not globally weaken detekt or use broad baselines or suppressions.

## File size and complexity limits

`scripts/check-code-size.py` (run by the quality gate and CI) enforces a ratchet recorded in `code-size-baseline.json`:

- Production Kotlin files may not exceed 1,500 lines. Files already over the limit are listed with their size and may shrink but never grow.
- The number of `LongMethod`, `CyclomaticComplexMethod`, `LongParameterList`, `TooManyFunctions`, `LargeClass`, `NestedBlockDepth`, and `ComplexCondition` suppressions, function-level and file-level, may not increase. When a change removes some, lower the baseline in the same change with `scripts/check-code-size.py --update`.
- Never raise a baseline entry or add a file to it to make a change pass. A pure rename of a listed file may move its entry, with the same or a lower size, and the PR must say so.

When adding a feature:

- Do not add new state, effects, coroutines, or IO to a file over 1,500 lines or to a function that already carries a complexity suppression. Put them in a state holder, ViewModel, or helper that the feature owns, and call it from the existing code.
- Do not extend an existing complexity suppression to cover new code, and do not add `@file:Suppress` for complexity rules.
- If a change would push a file past the limit, split the file in the same PR along feature or responsibility boundaries, or stop and report it. Preserve behavior as described above when splitting.
- Prefer one owner per feature over passing many `MutableState` values or callback bundles down from a screen.

## Quality gate

For code changes intended to be committed or pushed, run `scripts/quality-gate.sh`. It is the canonical local repository gate and mirrors the required Gradle checks plus `git diff --check`. It does not run instrumented tests; CI's separate `watch-instrumented` job runs a listed set of watch classes on an emulator.

- During implementation, prefer focused checks for affected behavior or files; run focused tests when changing behavior.
- Before opening or updating a PR with substantive code changes, run the full gate and treat a pass as the main local pre-PR verification. Do not rerun it after every small follow-up edit: use the narrowest applicable checks when unrelated areas cannot be affected. Rerun the full gate before declaring the PR ready if the branch changes materially after its last pass.
- After a passing gate, run additional APK assembly, Android-test or instrumentation compilation, opt-in builds, benchmarks, or other expensive checks only when required by the changed subsystem, relevant repository documentation, or the task, or to address a concrete unresolved risk outside the gate's coverage. State the specific risk before each additional expensive check.
- Summarize successful build/test output concisely; inspect or surface verbose output only for relevant failures, warnings, or diagnostics.
- Real-device validation remains separate and required for GPS, sensors, hardware quirks, battery/runtime, or other device-dependent behavior.

Do not report work as complete, ready to merge, or CI-clean unless the applicable checks passed. If the full gate cannot run, state what was not run and why.

## Hardware and real-world validation

CI does not substitute for real-device or real-world validation when behavior depends on GPS, sensors, barometer, hardware quirks, battery/runtime behavior, or physical-world calibration. Report required but unperformed validation explicitly.

Do not claim performance, battery, location-accuracy, or heading improvements without comparable before/after evidence appropriate to the claim. Distinguish test results from real-device measurements.

## Branch and PR hygiene

- Keep one coherent task per branch and PR, starting from an up-to-date intended base branch.
- Before staging or committing, inspect `git status` and the staged diff.
- Do not silently absorb unrelated files, version bumps, formatting, diagnostics, or work from another task; stop and report unexpected changes.
- Never discard, rewrite, apply, or drop unrelated stashes or backups. Preserve a recoverable reference before reworking overlapping changes.
- Use `--force-with-lease` instead of plain `--force` when needed; never rewrite a recovery/backup branch for integration.

## Completion report

Before reporting completion, state:

- what behavior/files changed and what was intentionally left untouched;
- focused tests run, full quality-gate result, and `git diff --check` result;
- any lint suppressions added and why;
- real-device/hardware validation performed, still required, or unavailable; and
- unrelated work discovered and left untouched.

Do not hide remaining failures or silently change scope merely to make CI pass.
