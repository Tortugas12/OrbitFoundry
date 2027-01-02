# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: b3c378eced1df5e5d8625d1eac7273e9a1c23c17

## Current branch
`UI-unload-bar-and-night-light` (VERSION `1.2.3`): cargo ship unloading bar now drains from full to empty, and the built-in Landing Pad and cargo ships follow planet day/night lighting (darkening at night on the Moon).

## Done
- Updated `SceneShips.kt`, `LandingPadPanel.kt`, and `strings.xml` so unloading ships start at 100% full and drain down to 0% (`Cargo left: X / Y`) as cargo enters the Silo.
- Moved the Landing Pad sprite inside `inLight` in `LandingPadDrawing.kt` and wrapped cargo ship hulls and cargo icons in `inLight` in `CargoShips.kt` (passing `view.light` from `SceneDrawing.kt`) so both darken during lunar night while engine flames and progress badges remain bright.
- Added `UnloadingBarTest.kt` and verified full local suite, Roborazzi screen review, GitHub CI (`53267643160`), and Emulator Tests (`53267642264` across `phone-portrait`, `tablet-landscape`, `desktop-resizable`).

## Next step
- Pull request opened and ready for owner review and merge (no approval labels needed).

## Known problems and what was not tested
- Animations and live lunar night transition on device (GitHub emulators disable system animations); owner should check Moon night lighting on a visiting ship by hand.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
