# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: eec3f65c51e4f6c356a4c349966a35075663f2a3

## Current branch
`UI-landing-pad-solar-polish` (VERSION `1.2.1`): Landing Pad moved above the Common Silo with real moving conveyor artwork, cargo ship progress bar moved above the rocket, unloading ships hidden from Solar System orbit with non-flashing orbital wait state, planet flags removed, and realistic pinned-axis spinning globes at 1:1 real-life rates.

## Done
- Moved `SceneLayout.landingPad` directly above the Common Silo on all screen sizes (reserving vertical strip above the Silo in `SceneArranger.kt` for portrait and `acrossRows`) and replaced the plain line in `LandingPadDrawing.kt` with `BeltDrawing.kt`'s `drawPart` moving conveyor artwork.
- Moved cargo ship loading/unloading progress bars and badges above the rocket in `CargoShips.kt` so Launch Pad level pills never block them.
- Filtered `isUnloading` ships out of `shipsOnMap` (`SolarMapOverlays.kt`) and added `isWaiting` to `ShipOnMap` (`SolarSystemDrawing.kt`) to prevent flashing dotted flight lines for orbital-queued ships.
- Removed planet flags on the Solar System map and added seamless 2:1 spinning globe textures for Earth, Moon, Mars, Europa, and Jupiter (plus 2D tumbling for Belt) in `WorldDrawing.kt` and `JourneyArt.kt`, recorded in `docs/decisions/0002-spinning-globe-textures.md`.
- Added unit tests in `LandingPadAndSpinTest.kt` and verified full local suite, GitHub CI (`53251505186`), and Emulator Tests (`53251506072` across `phone-portrait`, `tablet-landscape`, `desktop-resizable`). Audited all 3 screenshots and logcats clean.

## Next step
- Ready for pull request when the owner asks (zero existing tests modified; no approval labels needed).

## Known problems and what was not tested
- Animations (moving Landing Pad conveyor, smooth 60fps ship flight, and slow 1:1 real-time planet spin) cannot be watched on GitHub's headless emulators because system animations are disabled there; owner should check motion by hand.
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).

## Screen pictures (`chore-ui-screenshots`)
Tests now picture every screen on five sizes; see `docs/ui-review.md`. First review found, not yet fixed:
- Small phone: district temperature labels overlap each other (Power Ridge/Spaceport, Quarry/Foundry Row).
- Small phone and large text: "MW needed" is lost from the power card.
- Small phone and large text: "Always" and "Never" split mid-word in Settings.
- Large text: "Show messages from the crew" runs into its switch.
