# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 6b9ecd3da930c05df84c1eec980151e3b6413b61

## Current branch
`feat-dyson-station-rework` (VERSION `1.3.0`): Solar Construction Station in solar orbit, cohesive dark-metal layered Dyson Sphere art, 6 unique empire-wide perks (active only after each deployment cinematic), 5-world cargo shipping to the Station Vault, offline-capable real-time build timers, interactive 3-Act Ignition Finale & Act I cliffhanger, and step-by-step Dyson cheat codes.

## Done
- Generated 8 cohesive dark-metal transparent WebP sprites (`dys_foundation_ring`, `dys_power_collector`, `dys_mirror_sail`, `dys_cooling_ring`, `dys_control_station`, `dys_core`, `dys_sphere`, `dys_construction_station`) aligned to one Sun-centered sphere geometry; recorded in `docs/decisions/0004-dyson-station-and-art.md`.
- Implemented the **Solar Construction Station** (`DysonStation.kt`, `DysonStationScreen.kt`, `DysonStationCanvas.kt`, `DysonStationCards.kt`, `SolarStationPopup.kt`, `SolarStationMapDrawing.kt`) unlocked by Earth Research project `DYSON_STATION_DEPLOY` after Europa's `SUPERCONDUCTION`:
  - Orbiting station next to the Sun on the Solar System map, with live under-construction Dyson Sphere layers and animated welding arcs.
  - 3 cargo docking berths + Station Material Vault receiving multi-world cargo rockets (`toDysonStation = true`), plus Construction Bay with sequential offline-capable real-time timers (30m → 3h).
  - 6 unique empire-wide perks (`+25%` mining, `+35%` power, `+25%` smelting/crafting, `-25%` power demand, `+40%` cargo speed & capacity, and Dyson Overdrive `+100%` power / `+25%` all output) that stay inactive until the part's deployment cinematic completes (including when a build finishes offline).
- Built the interactive **3-Act Ignition Finale & Act I Cliffhanger** (`SphereFilm.kt`, `SphereFilmDrawing.kt`, `SphereFinaleOverlays.kt`, `SphereScreen.kt`): Ignite Dyson Sphere hold, Act 1 Triumph, Act 2 Power Surge & Overload, Act 3 Reality Rift with alien starfield & anomaly telemetry, and replayable "End of Act I — To Be Continued" recap.
- Added 7 step-by-step Dyson cheat codes (`STATION`, `RING`, `COLLECTOR`, `SAIL`, `COOLING`, `CONTROL`, `CORE`) in `DysonCheats.kt`.
- Verified full local suite (`scripts/guard`, `:core-sim:test`, `:app:testDebugUnitTest`, `:core-platform:test`, `detekt`, `:app:lintDebug`, `assembleDebug`, `ktlintCheck`), Roborazzi screen review across all 5 window sizes (including new `10-dyson-station` and `11-dyson-assembly` with zero `layout-problems.txt` issues), GitHub CI (`53280280351`), and Emulator Tests (`53280279417` across `phone-portrait`, `tablet-landscape`, `desktop-resizable`).

## Next step
- Pull request opened for owner review, test APK download, and merge (needs the `test-change-approved` label for `DysonSphereTest.kt`).

## Known problems and what was not tested
- Live animations (3-Act Ignition Finale, Solar Construction Station welding arcs, and docking motion) on a real device — GitHub emulators disable system animations; owner should test these using the PR's test APK and cheat codes (`STATION`, `RING`, `COLLECTOR`, `SAIL`, `COOLING`, `CONTROL`, `CORE`).
- `:core-ui:lintDebug` has 3 pre-existing `ProduceStateDoesNotAssignValue` errors (tracked separately).
