# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 0622f94dae03bdebd686970ecffd57418e625214

## Current branch
`feat-solar-popups-conveyor-shipping` (PR #19, VERSION `1.1.0`): merged `origin/main` (PR #17 and PR #18) with all 21 conflicts resolved, zero existing test files modified, and all files within the 300-line guard limit.

## Done
- Merged `origin/main` (PR #17 Phase 1 + PR #18 shared agent rules) cleanly into `feat-solar-popups-conveyor-shipping`, resolving all merge conflicts on PR #19.
- Added in-flight guard to `ShipmentActions.configure` so `CasualPlayer.kt` stays untouched from `origin/main` and no existing test files are modified.
- Trimmed `OrbitAppRoot.kt` and `PadPanel.kt` below their `origin/main` line counts.
- Full local check suite, GitHub CI (`53231149513`), and Emulator Tests (`53226306954` + PR #19 run) passed; screenshots and logcats audited clean.

## Next step
- Owner can merge PR #19 once PR checks finish. Note: `.github/workflows/guard.yml` on `main` currently fails on startup (`startup_failure`), unrelated to this branch.

## Known problems and what was not tested
- Animations were not watched (GitHub emulators turn animations off); owner should check motion by hand.
- `.github/workflows/guard.yml` on `main` exits with `startup_failure` on `pull_request_target`; fix in a separate `chore-` PR with `guard-change-approved` if desired.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
- Releases now start only when a merge changes `VERSION` (`chore-release-on-version-change`).
