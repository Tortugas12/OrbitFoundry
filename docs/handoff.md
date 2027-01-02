# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 1721d5a9cb82e7c8eb7db25e5e940d708aa1817d

## Current branch
`UI-unload-bar-and-night-light` (VERSION `1.2.3`): cargo ship unloading bar now drains from full to empty, and the built-in Landing Pad and cargo ships follow planet day/night lighting (darkening at night on the Moon).

## Done
- Updated `SceneShips.kt`, `LandingPadPanel.kt`, and `strings.xml` so unloading ships start at 100% full and drain down to 0% (`Cargo left: X / Y`) as cargo enters the Silo.
- Moved the Landing Pad sprite inside `inLight` in `LandingPadDrawing.kt` and wrapped cargo ship hulls and cargo icons in `inLight` in `CargoShips.kt` (passing `view.light` from `SceneDrawing.kt`) so both darken during lunar night while engine flames and progress badges remain bright.
- Added `UnloadingBarTest.kt`.

## Next step
- Run full local suite, inspect Roborazzi screenshots, commit, push, run GitHub CI & `emulator-tests.yml`, record `Last green commit`, and open PR.

## Known problems and what was not tested
- Animations and live lunar night transition on device (GitHub emulators disable system animations); owner should check Moon night lighting on a visiting ship by hand.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
