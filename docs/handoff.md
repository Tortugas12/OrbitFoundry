# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 1721d5a9cb82e7c8eb7db25e5e940d708aa1817d

## Current branch
`UI-layout-solar-voyage-fixes` (VERSION `1.2.2`): fixed the four layout issues from `docs/ui-review.md`, widened Europa's orbit and moved Solar System labels to the top layer, and fixed the Belt-to-Earth repeat voyage freeze.

## Done
- Fixed the repeat-voyage black-screen freeze in `VoyageScreen.kt` (and guarded `SphereScreen.kt`) so repeat voyages always complete when time reaches the end and Skip finishes immediately; extracted `VoyageArrivalCard.kt` to shrink `VoyageScreen.kt`.
- Widened Europa's orbit around Jupiter in `SkyMap.kt` (`reach = 3.35f`, `moonReach = 0.88f`) so Europa never clips Jupiter at any angle, and moved all Solar System labels to a final top pass in `SolarSystemDrawing.kt` (`drawAllLabels`).
- Fixed all four screen-picture layout problems:
  - Compacted side-by-side district signs on narrow small-phone screens (`SignDrawing.kt`).
  - Stacked Power card `made`/`needed` labels vertically on all widths (`TopHudBar.kt`).
  - Switched 5-option `ChoiceSection` to `FlowRow` and added `weight(1f)` + `12.dp` spacing on switch rows (`SettingsControls.kt`, `SettingsPanel.kt`).
- Added unit tests in `SolarOrbitAndVoyageFixTest.kt`, verified all 5 Roborazzi `layout-problems.txt` files are empty and every touched screen passes across all 5 sizes, and verified full local suite, GitHub CI (`53263788028`), and Emulator Tests (`53263787315` across `phone-portrait`, `tablet-landscape`, `desktop-resizable`).

## Next step
- Pull request opened and ready for owner review and merge (no approval labels needed).

## Known problems and what was not tested
- Live voyage playback and animations on a real device (GitHub emulators disable system animations); owner should check Belt-to-Earth travel and motion by hand.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
