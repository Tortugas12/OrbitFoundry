# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 4947edbdcb2bb21640d7dfe8ae677c90b52adf44

## Current branch
`feat-solar-popups-conveyor-shipping` (VERSION `1.1.0`): merged `origin/chore-agent-rules`, implemented top-bar decluttering (2-row layout), Solar System Planet Popups, Request Resources, Supply Missions overview, distance-based milestone-accelerated round-trip shipping, empty Launch Pad sprites, and sorter Y-sorting. No PR opened yet (waiting for owner).

## Done
- Merged `origin/chore-agent-rules` cleanly with zero conflicts; kept app-scoped crash/freeze check in `scripts/emulator.sh`.
- Renamed branch from `feat/solar-popups-conveyor-shipping` to `feat-solar-popups-conveyor-shipping` and bumped `VERSION` to `1.1.0`.
- Split oversized files to meet the 300-line rule guard (`PlanetPopupSections.kt`, `LaunchPadStatusSection.kt`, `RequestResourcesControls.kt`, `SolarMapOverlays.kt`, `SceneShips.kt`, `ShippingFlights.kt`, `CasualShipping.kt`).
- Full local check suite passed (`scripts/guard` unit tests, `:core-sim:test`, `test`, `detekt`, `ktlintCheck`, `:app:lintDebug`, `assembleDebug`, `bundleRelease`).
- GitHub CI (`53226307778`) and Emulator Tests (`53226306954` — `phone-portrait`, `tablet-landscape`, `desktop-resizable`) passed; screenshots and logcats audited with zero app crashes, freezes, or errors.

## Next step
- Wait for the owner to request opening a PR (and add the `test-change-approved` label for the 4 Phase 1 test files updated for the new UI/shipping behavior).

## Known problems and what was not tested
- Four existing test files (`WorldSwitchInstrumentedTest.kt`, `JourneyScreensTest.kt`, `MarsTest.kt`, `ShippingTest.kt`) were updated in Phase 1 to match the owner-requested UI/shipping changes; requires `test-change-approved` label on PR.
- Animations were not watched (GitHub emulators turn animations off); owner should check motion by hand.
- Pre-existing minor overlap noticed on `phone-portrait` screenshot: the crew toast ("Dot, engineer") slightly overlaps the "Day 1, 8:00 AM" pill on narrow portrait screens (unrelated to this branch).
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
