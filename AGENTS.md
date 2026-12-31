# AGENTS.md — Orbit Foundry Engineering Guardrails (Source of Truth)

This file is the **single source of truth** for all automated agents and contributors working in `Tortugas12/OrbitFoundry` (`com.orbitfoundry.app`).

The game itself is specified in **[docs/v3-design.md](docs/v3-design.md)**, which wins over `orbit-foundry-v1-plan.md` and `docs/v2-design.md` wherever they differ.

## 1. Workflow & Branching

- **Initial Bootstrap (Stage 2, empty repo only):** Antigravity (Gemini 4 Neon Medium) pushes the initial v1 scaffold, implementation, docs, guardrails, and workflows straight to `main`.
- **Stage 3 Audit & Post-Bootstrap Work:** Always fetch fresh `main` first (`git fetch origin && git checkout main && git pull --ff-only origin main`), then create a standardized branch (`audit/orbit-foundry-v1`, `feat/<slug>`, `fix/<slug>`, `chore/<slug>`), commit fixes there, and open a PR targeting `main`. **Never auto-merge.**
- **Git Hygiene:** Never run `git add -A` when `build/`, `.gradle/`, `.cxx/`, `test_artifacts/`, or `*-bundle.zip` files exist. Never commit `.jks`, `.keystore`, `key.properties`, or `local.properties`.

## 2. Protected Paths & Quality Gates

- **Never weaken, raise thresholds on, or disable** `config/detekt/detekt.yml`, `.editorconfig`, Android Lint rules, or existing tests to force CI green.
- **Zero `@Suppress` or `@SuppressLint`** annotations anywhere in Kotlin/Java source or tests. Fix the underlying design issue instead.
- **Toolchain:** Pin JDK 21 (`toolchainVersion=21`). Keep Gradle dependencies centralized in `gradle/libs.versions.toml`.
- Protected files requiring explicit owner approval before modifying:
  - `LICENSE`
  - `config/detekt/detekt.yml`
  - `.editorconfig`
  - `.github/workflows/release.yml`

## 3. Architecture & `core-sim` Purity Rules

- Strictly maintain the 4-module dependency graph: `app` → `core-ui` / `core-platform` → `core-sim`.
- `core-sim` must have **zero** `android.*` or `androidx.*` imports.
- `core-sim` must be **100% deterministic**: never call `System.currentTimeMillis()`, `Instant.now()`, or unseeded `Random` inside simulation code. Inject timestamps and RNG seeds explicitly.
- Pure reducer contract: `step(state, deltaSec, inputEvents) -> (newState, emittedEvents)`.

## 4. Offline Progress & Gameplay Invariants

- **Offline Cap:** Strictly clamped to `43,200` seconds (**12 hours**). Negative clock skew clamps to `0`.
- **Away Pace:** Factories work at `0.25` of their speed offline (`OfflineCatchUpEngine.AWAY_PACE`), for what they make and use alike. Ships, nights, batteries and rebuilding run on normally, and nothing is ever lost.
- **Coarse Tick Resolution:** 1-minute deterministic ticks (`deltaSec = 60`, max 720 ticks + remainder).
- **Strict Accumulation Only:** Offline ticks may accumulate resources, evaluate soft-throttling, and carry on deliveries that are already set up. Offline ticks must perform **zero** auto-upgrades, **zero** auto-builds, and **zero** decisions that belong to the player.
- **100% Dismantle / Swap Refund:** Removing or swapping a building must always restore 100% of its build and level costs. Moving is free.
- **Evolution Fees:** The one thing that is never refunded. The fee is marked as such, is the same at every level, and rebuilding must never avoid it. An open choice never blocks an upgrade.
- **No Dead Ends:** Every idea on the road to the Moon must turn up for every play style (`PacingTest`). A launch never costs anything, however it ends.
- **Soft-Throttling Floor:** `throttle = min(planet power, district heat)` clamped to a safe floor (`0.25`), so no planet ever deadlocks at zero output.
- **Districts & Links:** Power is shared by the planet, heat stays in its district. Links and fit bonuses only add output, never input demand or a penalty.
- **Common Silo:** Each planet has exactly one silo. It can be upgraded, never moved or dismantled. Its space is split by the player, for free. The shares always add up to all of it. A building whose product has no room makes only what the next one takes, or waits and uses nothing. A new split is a draft until confirmed, and a loss above the player's limit must ask first. A resource gets space by itself when it first becomes available, without any goods being lost.
- **Honest Previews & Advice:** Every previewed number comes from carrying the action out on a copy of the game. Advice only names actions the rules allow right now, and the goal pill never shows a time.
- **No Forbidden Features:** Zero enemies/combat, zero ads/IAP, zero conveyor-belt tile grids (belts are laid by the game, never by the player), zero dedicated backend servers.

## 5. Compose & UI Trap Checklist (Mandatory Pre-Commit / Audit)

1. **Modifier ordering:** Always apply `widthIn` / `heightIn` constraints **before** `fillMaxWidth` / `fillMaxHeight` / `fillMaxSize`.
2. **Effect capture safety:** Always wrap mutable state and callback lambdas with `rememberUpdatedState` inside `LaunchedEffect` and `pointerInput`.
3. **Overlay & sheet clearance:** Suppress persistent HUD overlays/docks over open drawers or modal sheets, and enforce shared-wrapper bottom clearance rather than per-screen hacks.
4. **Pager/carousel safety (if added):** Filter `settledPage` by `!isScrollInProgress`, never abort `animateScrollToPage` on `isScrollInProgress`, and cover rapid back-to-back input with Compose UI tests.
5. **Centralized strings:** Put every user-facing label, badge description, tooltip, FTUE hint, empty state, and Settings string in `res/values/strings.xml` from day 1. Run `rg` sweeps after any rename.
6. **Colorblind-safe indicators & 3-theme parity:** Every bottleneck/status badge pairs color with a distinct geometric shape/icon. Theme tokens (Deep Space Indigo default, OLED Neon, NASA Ceramic), number formatting (Short-Suffix / Scientific), temperature unit (°F / °C), display size, crew messages, and mute toggles apply uniformly across the scene, panels, offline summary, and Settings.
7. **Scene coverage:** The camera must never show past the edge of the scene, and buildings must never overlap in any window. `SceneGeometryTest` checks both; keep it passing for new layouts.
8. **Gradients:** Three colors at most per `Brush`. Four in one freeze the emulators that CI runs (see `Thermometer.kt`).

## 6. Play Desktop & Adaptive UI Rules

- Manifest must declare:
  - `android:appCategory="game"`
  - `android:resizeableActivity="true"`
  - No fixed `android:screenOrientation` lock and no min/max aspect-ratio locks
  - `<uses-feature android:name="android.hardware.touchscreen" android:required="false" />`
  - `<uses-feature android:name="android.hardware.type.pc" android:required="false" />`
  - `android:configChanges="orientation|screenLayout|screenSize|smallestScreenSize"`
- State must survive resize and config changes via `ViewModel` + `SavedStateHandle`. Multi-resume safe.
- Support touch, mouse (hover tooltips, scroll-wheel zoom, right-click quick upgrade), and keyboard (`Space` overdrive, `C` catch the supply shuttle, `1`–`3` tabs, `Esc` step back, `Tab`/Arrows + `Enter` traversal).

## 7. Persistence & GPGS v2

- Local saves use atomic write-to-temp + flush + rename (`orbit_foundry_save.json` + `.bak.json`).
- Saves from before schema 3 start a fresh game with one notice. Saves from a **newer** app must never be overwritten, locally or in the cloud.
- GPGS v2 Snapshots auto-merge when one save strictly dominates; present a clean Pick Save dialog on divergence.
- Provide a graceful `LocalOnlyGamesAdapter` fallback whenever Play Console IDs are unconfigured (debug builds, headless CI, emulators without Play Store).
- Provide SAF JSON export/import in Settings.

## 8. Cold-Eyes Verification Before Handover

Before handing off any branch or PR:
1. Run all feasible checks: `:core-sim:test`, `:app:testDebugUnitTest`, `detekt`, `ktlintCheck`, `:app:lintDebug`, `:app:assembleDebug` (and emulator tests when KVM is available).
2. Diff `config/` and existing test files against `main` to verify zero weakened rules.
3. Audit actual runtime UI wiring (not just unit tests) to confirm helpers are invoked, input handoffs work, and state persists across user flows.
