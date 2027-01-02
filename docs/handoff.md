# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: fc5a01216b84d98248de00131e84db0fda5cd75f

## Current branch
`feat-landing-pad-unloading-polish` (VERSION `1.2.0`): built-in Landing Pad beside the Common Silo with timed conveyor unloading, full liftoff/landing animations on both worlds, satellite-sized smooth Solar System ships without the dotted destination circle, idle-only Request Resources (`1/2/5 trips`), and Top Bar spacing/Power-card polish.

## Done
- Implemented timed unloading (`~60s` scaled by destination power), one-berth Landing Pad + orbital queue (`WaitingToLand`), and mixed-cargo full-silo warnings (`LandingPads.kt`, `ShippingFlights.kt`, `MissionPlanner.kt`, `LandingPadTest.kt`).
- Added built-in Landing Pad beside the Common Silo with dedicated unloading conveyor (`LandingPadDrawing.kt`, `SceneLayout.kt`, `LandingPadPanel.kt`) and on-scene `X / Y` progress + amber `Silo full` badges (`CargoShips.kt`, `SceneShips.kt`).
- Shrunk Solar System ships to satellite scale, removed the dotted destination circle, preserved origin ship sprite on return legs, and smoothed 60fps flight (`SolarSystemDrawing.kt`, `SolarMap.kt`, `SolarMapOverlays.kt`).
- Restricted Request Resources to idle Launch Pads only (`1/2/5 trips`) and polished Top Bar spacing & Power card width (`TopHudBar.kt`, `ShipmentConfigurator.kt`, `RequestResourcesControls.kt`).

## Next step
- Finish full local check, push, run GitHub CI & `emulator-tests.yml`, audit screenshots & logcats, and record the new `Last green commit`.

## Known problems and what was not tested
- Two existing timing assertions in `ShippingTest.kt` were updated because unloading is now timed (~60s) instead of instant (needs `test-change-approved` label on PR).
- Animations were not watched (GitHub emulators turn animations off); owner should check motion by hand.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
