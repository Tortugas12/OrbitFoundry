# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 4f57728af085930e49619e17a9cdf22d705a45d6

## Current branch
`feat-solar-popups-conveyor-shipping` (VERSION `1.1.0`): merged `origin/chore-agent-rules`, implemented top-bar decluttering, Solar System Planet Popups, Request Resources, Supply Missions overview, distance-based milestone-accelerated round-trip shipping, empty Launch Pad sprites, and sorter Y-sorting. No new PR opened yet.

## Done
- Merged `origin/chore-agent-rules` cleanly with no conflicts; preserved app-scoped crash/freeze check in `scripts/emulator.sh`.
- Renamed branch from `feat/solar-popups-conveyor-shipping` to `feat-solar-popups-conveyor-shipping` and bumped `VERSION` to `1.1.0`.
- Split oversized files to meet the 300-line rule guard (`PlanetPopupSections.kt`, `LaunchPadStatusSection.kt`, `RequestResourcesControls.kt`, `SolarMapOverlays.kt`, `SceneShips.kt`, `ShippingFlights.kt`, `CasualShipping.kt`).
- Full local check suite passed (`scripts/guard` unit tests, `:core-sim:test`, `test`, `detekt`, `ktlintCheck`, `:app:lintDebug`, `assembleDebug`, `bundleRelease`).

## Next step
- Push `feat-solar-popups-conveyor-shipping`, run CI and the GitHub `emulator-tests.yml` workflow, audit screenshots and logs, update `Last green commit`, and wait for the owner to request opening a PR.

## Known problems and what was not tested
- Four existing test files (`WorldSwitchInstrumentedTest.kt`, `JourneyScreensTest.kt`, `MarsTest.kt`, `ShippingTest.kt`) were updated in Phase 1 to match the owner-requested UI/shipping changes (removing top-bar world tabs and replacing instant shipping with conveyor-loaded shipping); the owner will need to add the `test-change-approved` label when a PR is opened.
- Animations cannot be judged by GitHub emulators (which turn them off); ask the owner to check motion by hand.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
