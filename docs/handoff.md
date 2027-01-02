# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 57b1792dfc2bc3d56ab8e74b1b22d73d62378a6a

## Current branch
`feat-landing-pad-unloading-polish` (VERSION `1.2.0`): built-in Landing Pad beside the Common Silo with timed conveyor unloading, full liftoff/landing animations on both worlds, satellite-sized smooth Solar System ships without the dotted destination circle, idle-only Request Resources (`1/2/5 trips`), and Top Bar spacing/Power-card polish.

## Done
- Implemented timed unloading (`~60s` scaled by destination power), one-berth Landing Pad + orbital queue (`WaitingToLand`), and mixed-cargo full-silo warnings (`LandingPads.kt`, `ShippingFlights.kt`, `MissionPlanner.kt`, `LandingPadTest.kt`).
- Added built-in Landing Pad beside the Common Silo with dedicated unloading conveyor (`LandingPadDrawing.kt`, `SceneLayout.kt`, `LandingPadPanel.kt`) and on-scene `X / Y` progress + amber `Silo full` badges (`CargoShips.kt`, `SceneShips.kt`).
- Shrunk Solar System ships to satellite scale, removed the dotted destination circle, preserved origin ship sprite on return legs, and smoothed 60fps flight (`SolarSystemDrawing.kt`, `SolarMap.kt`, `SolarMapOverlays.kt`).
- Restricted Request Resources to idle Launch Pads only (`1/2/5 trips`) and polished Top Bar spacing & Power card width (`TopHudBar.kt`, `ShipmentConfigurator.kt`, `RequestResourcesControls.kt`).
- Verified full local suite (`test`, `detekt`, `ktlintCheck`, `:app:lintDebug`, `assembleDebug`, `bundleRelease`), GitHub CI (`53239918954`), and Emulator Tests (`53239917716` across `phone-portrait`, `tablet-landscape`, `desktop-resizable`). Audited all 3 screenshots and logcats clean.

## Next step
- Ready for pull request when the owner asks (add `test-change-approved` label for the 2 updated unloading-time assertions in `ShippingTest.kt`).

## Known problems and what was not tested
- Two existing timing assertions in `ShippingTest.kt` were updated because unloading is now timed (~60s) instead of instant (needs `test-change-approved` label on PR).
- Animations were not watched (GitHub emulators turn animations off); owner should check motion by hand.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
- Only merging a `release-` branch publishes a release (`chore-release-on-version-change`).
- Pull requests build a signed release APK and a debug APK (`chore-signed-test-apk`, PR #22).
- Emulator tests skip pull requests that do not touch the app (`chore-skip-emulators`).

## Screen pictures (`chore-ui-screenshots`)
Tests now picture every screen on five sizes; see `docs/ui-review.md`. First review found, not yet fixed:
- Small phone: district temperature labels overlap each other (Power Ridge/Spaceport, Quarry/Foundry Row).
- Small phone and large text: "MW needed" is lost from the power card.
- Small phone and large text: "Always" and "Never" split mid-word in Settings.
- Large text: "Show messages from the crew" runs into its switch.
