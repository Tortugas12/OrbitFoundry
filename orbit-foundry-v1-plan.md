# Orbit Foundry — Stage 1 Engineering Plan (v1.0 — Bootstrap Edition)

**Document Type:** Pure Engineering Plan (NO implementation game code)  
**Repository:** `Tortugas12/OrbitFoundry` (greenfield Android / Kotlin / Jetpack Compose, **private/closed-source**)  
**License:** **All Rights Reserved** — Copyright © 2026 Rob Garbe  
**Canonical Package / Application ID:** `com.orbitfoundry.app`  
**Artifact Format:** Single Android App Bundle (`.aab`) targeting Phone, Tablet, and Googlebook (Google Play Desktop)  
**Toolchain:** JDK 21 (`toolchainVersion=21`), Gradle Kotlin DSL, Kotlin 2.x, Jetpack Compose + Material 3, Detekt, ktlint  
**Three-Stage Bootstrap Workflow:**
- **Stage 1 (Gemini):** Produces this plan, the bootstrap `.zip` bundle (`AI Dev/Projects/OrbitFoundry/Bundles/orbit-foundry-bootstrap-v1.zip`), and backs up the private release keystore & secrets (`AI Dev/Projects/OrbitFoundry/Secrets/`).
- **Stage 2 (Antigravity / Gemini 4 Neon Medium):** Bootstraps the empty repository directly onto **`main`** (including all docs, `LICENSE`, guardrails, workflows, and full v1 implementation).
- **Stage 3 (Claude / Opus 5.6):** Pulls fresh `main`, creates branch **`audit/orbit-foundry-v1`**, reviews code/CI/emulator matrix tests, pushes all fixes to `audit/orbit-foundry-v1`, and opens a PR back to `main` for manual user merge.

---

## 1. Project Overview & Non-Goals

### 1.1 Vision
Orbit Foundry is a relaxing, ad-free casual factory and incremental game blending *Egg, Inc.* steady pacing with peaceful *Satisfactory* / *Dyson Sphere Program* orbital expansion. Players build finite orbital production rings around five Solar System bodies, link them with automatic shuttle cargo routes, balance power and thermal budgets with gentle amber soft-throttling, construct a Dyson Sphere around the Sun, and trigger **FTL Travel** (prestige) to new star systems carrying permanent **Star-Chart Relics** and **FTL Blueprints**.

### 1.2 Explicit v1 Non-Goals
- Zero enemies, combat, turrets, or destructive hazards.
- Zero ads, rewarded video prompts, or in-app purchases (IAP).
- Zero conveyor-belt or free-form tile placement grids.
- Zero dedicated backend server or custom multiplayer infrastructure.
- Zero external game engines (Unity / Godot / Unreal); native Jetpack Compose Canvas only.
- Zero offline auto-upgrades, auto-builds, or auto-decisions.

---

## 2. Architecture & Module Separation

| Module | Dependencies | Responsibilities | Verification Tier |
| :--- | :--- | :--- | :--- |
| `core-sim` | Pure Kotlin stdlib + `kotlinx-serialization` (zero Android deps) | Deterministic game state, tick reducer, Earth 4-stage chain + Fuel, 5-body Solar System, ring slot rules, power/heat soft-throttling, cargo route transit queue, Dyson Sphere assembly, FTL prestige & seeded star-system generator, 1-minute coarse offline catch-up engine, save schema & migrations, number formatter. | JVM unit tests & headless balance sims (milliseconds). |
| `core-ui` | Compose Runtime/UI/Foundation/Material 3 | Design tokens for 3 themes, typography, colorblind-safe status badge primitives, shared Canvas drawing helpers (orbital rings, glows, shuttle arcs, Dyson segments), inspector sheets & hover tooltips. | Compose preview rendering, layout & contrast checks. |
| `core-platform` | Android Core, GPGS v2, atomic file I/O | Atomic local JSON save (`orbit_foundry_save.json` + `.bak.json`), SAF JSON export/import, GPGS v2 Snapshots cloud sync + achievements, conflict state machine, graceful `LocalOnlyGamesAdapter` fallback. | Unit tests with fakes + instrumented storage tests. |
| `app` | Android App, Compose Navigation, Lifecycle ViewModel, WindowSizeClass, Audio/Haptics | Single `MainActivity`, adaptive multi-pane / two-level zoom screens, touch/mouse/keyboard input handlers, procedural SFX + haptics engine, Settings, diegetic FTUE, "While you were away" offline summary card. | Unit tests, Compose UI tests, emulator matrix (phone, tablet, desktop resizable). |

Dependency direction: `app` → `core-ui` / `core-platform` → `core-sim`. `core-sim` never imports `android.*`, `androidx.*`, or wall-clock APIs.

---

## 3. Data Model & Deterministic Simulation Contract

- **Earth Core 4-Stage Chain + Fuel:** **Ore → Alloys → Components → Hulls** + baseline **Fuel**.
- **5-Body Solar System (all stay alive and revisitable):**
  - **Earth:** Core chain + Fuel (balanced gravity & solar baseline; 8 → 12 ring slots).
  - **Moon:** **Helium-3** (low gravity halves launch fuel cost; limited passive heat rejection; 6 → 10 slots).
  - **Mars:** **Silica** (dust-cooling trade-off softened via cooling/Silica heat sinks; 6 → 10 slots).
  - **Asteroid Belt:** **Titanium** (zero gravity well, negligible launch fuel; low solar favors reactors/Helium-3; 6 → 10 slots).
  - **Europa / Gas Giant:** **Cryo-Ice / Deuterium** (super-cooling boost + Dyson/FTL fuel; long transit arc rewards capacity upgrades; 6 → 10 slots).
- **Connected Launch Pads / Mass Drivers:** Automatic shuttle cargo routes move batches deterministically between bodies and Dyson escrow; holding ring badge when destination storage is full (never loses cargo).
- **Dyson Sphere & FTL Travel (Prestige):** Combined resources from all 5 bodies construct Dyson segments around the Sun. Reaching 100% unlocks FTL Jump to a new seeded star system while archiving visited systems and preserving permanent **Star-Chart Relics**, **FTL Blueprints**, settings, and achievements.
- **Finite Ring Slots & Soft-Throttling:** `throttleFactor = min(powerRatio, thermalRatio)` clamped to `minFloor` (e.g., `0.25`) so nothing ever breaks or deadlocks. Over-budget slots show a gentle amber glow. **100% dismantle/swap refund** on all modules. **1–2 mutually exclusive tech choices** per run.
- **Active-First + Optional Overdrive:** Planning/optimization is core; optional Overdrive (`Space`/button) and drifting boost shuttles add bonus momentum with zero mandatory tapping.
- **Offline Progress Contract:** Strict **12-hour cap** (`43,200` s; negative clock skew clamps to `0`), simulated in coarse **1-minute deterministic ticks** (~720 steps max). Strictly accumulates resources and delivers scheduled cargo — **zero** auto-upgrades, auto-builds, tech choices, or FTL jumps. Crisp **"While you were away"** summary card on return.

---

## 4. Pacing Targets & Headless Balance Verification

- **Pacing Targets:** ~1–2 days per planet milestone; ~1–2 weeks of casual play to first FTL jump.
- **Headless `BalanceSimTest` (`core-sim`):**
  1. Deadlock-free 14-day simulated runs across multiple player archetypes.
  2. Smooth monotonic soft-throttle curve (`0.0` → `2.0` ratios), zero NaN/Infinity/negatives.
  3. 100% dismantle/swap refund invariance.
  4. Offline (1-min ticks) vs. Online (1-sec ticks) parity within `<= 2%` over 2h and 12h; zero auto-upgrades/builds.
  5. 12-hour cap (24h elapsed clamps to 720 ticks) and negative clock skew safety.
  6. `< 50 ms` execution budget for 720 offline ticks on standard JVM hardware.

---

## 5. Google Play Desktop & Adaptive UI Spec

- **Manifest:** `android:appCategory="game"`, `android:resizeableActivity="true"`, zero fixed orientation/aspect-ratio locks, `<uses-feature android:name="android.hardware.touchscreen" android:required="false" />`, `<uses-feature android:name="android.hardware.type.pc" android:required="false" />`, `android:configChanges="orientation|screenLayout|screenSize|smallestScreenSize"`, `ViewModel`/`SavedStateHandle` preservation, multi-resume safe.
- **Two-Level Zoom:** Macro **Solar System map** ↔ Micro **Planet Ring view** with colored + shape-coded status dot badges.
- **Responsive `WindowSizeClass`:** Compact (portrait phone, bottom sheets), Medium (foldable/small tablet rail), Expanded (tablet/Googlebook docked split layout).
- **Inputs:** Touch (tap, pinch-zoom, pan), Mouse (hover tooltips, scroll-wheel zoom, right-click quick inspect/upgrade), Keyboard (`Space` overdrive, `1`–`5` body focus, `Esc` zoom out, `Tab`/Arrows + `Enter` traversal).

---

## 6. Visual System, Themes, Audio & FTUE

- **Rendering:** Native Jetpack Compose Canvas stylized 2D vector / sci-fi glow art.
- **3 Tokenized Themes (v1):**
  - **Deep Space Indigo (default):** `#0E1326` BG, `#1C2541` Surface, `#F2A541` Amber, `#4EE1E8` Cyan, `#52D18A` Balanced
  - **OLED Neon:** `#000000` BG, `#12121A` Surface, `#00F0D5` Electric Teal, `#FF4D94` Magenta, `#7CF29C` Balanced
  - **NASA Ceramic:** `#F4F5F7` BG, `#E2E6EC` Surface, `#2D3748` Slate, `#F97316` Orange, `#16A34A` Balanced
- **Accessibility & Formatting:** Colorblind-safe geometric shapes paired with bottleneck colors, centralized `strings.xml` from day 1, short-suffix number format default with Scientific toggle in Settings.
- **Audio & Haptics:** Subtle procedural/synthesized SFX + gentle haptics with independent mute toggles.
- **FTUE:** Guided diegetic objectives right on the ring (no modal tutorial popups).

---

## 7. Google Play Games Services v2 & Release Signing

- **Persistence:** Atomic local JSON + `.bak.json`, SAF JSON export/import, GPGS v2 Snapshots (auto-merge if clean, Pick Save dialog on divergence) + v1 achievements, graceful local-only fallback when Play Console IDs are absent.
- **Release Signing Secrets (stored strictly outside Git in `AI Dev/Projects/OrbitFoundry/Secrets/` and GitHub Actions Secrets):**
  - `KEYSTORE_BASE64`
  - `KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`
- See `docs/GITHUB_SECRETS_SETUP.md` and `.github/workflows/release.yml`.

---

## 8. Guardrails & CI Workflows (Included in Bootstrap Zip)

- `AGENTS.md` (single source of truth) + thin `CLAUDE.md` pointer
- `config/detekt/detekt.yml`, `.editorconfig`, `.gitignore`, `.github/dependabot.yml`
- `.github/workflows/ci.yml` (`main`, `feat/**`, `fix/**`, `audit/**`, `chore/**`)
- `.github/workflows/emulator-tests.yml` (KVM matrix: `phone-portrait`, `tablet-landscape`, `desktop-resizable`)
- `.github/workflows/release.yml` (decodes `KEYSTORE_BASE64` into `$RUNNER_TEMP`, builds signed `.aab`/`.apk`, cleans up)

---

## 9. Phased Implementation Plan (Stage 2 → `main`)

1. **Phase 1:** Scaffold Gradle modules (`core-sim`, `core-ui`, `core-platform`, `app`) with JDK 21, version catalog, bootstrap files from this zip, deterministic `core-sim`, and `BalanceSimTest`.
2. **Phase 2:** Earth Canvas, two-level zoom, diegetic FTUE, 3 themes, colorblind-safe badges, centralized `strings.xml`, formatter toggle, and "While you were away" offline card.
3. **Phase 3:** Full 5-body Solar System, Launch Pads / automatic shuttle routes, 1–2 mutually exclusive tech choices, Dyson Sphere assembly, and FTL Travel prestige.
4. **Phase 4:** Play Desktop manifest, mouse/keyboard/touch input, synthesized SFX + haptics with mute toggles, GPGS v2 + local-only fallback, atomic JSON + SAF export/import, and Android instrumented tests matching `emulator-tests.yml`. Push cleanly to **`main`**.

---

## 10. Stage 3 Audit & PR Flow (Claude / Opus 5.6)

1. Pull fresh `main` and create branch `audit/orbit-foundry-v1`.
2. Follow `CLAUDE.md` and `AGENTS.md` strictly (no Drive access needed).
3. Verify CI (`ci.yml`) + emulator matrix (`emulator-tests.yml`), audit `core-sim` purity, offline rules, Compose traps, Play Desktop manifest/inputs, and zero weakened configs or suppressions.
4. Push all fixes to `audit/orbit-foundry-v1` and open a PR back to `main`. **Never auto-merge.**
