# Orbit Foundry

**Orbit Foundry** is a relaxing, ad-free casual factory and incremental game for Android (`com.orbitfoundry.app`), designed for phones, tablets, and Googlebook / Google Play Desktop.

Players build automated orbital production rings across a 5-body Solar System, link worlds with automatic shuttle cargo routes, balance power and thermal budgets through gentle amber soft-throttling, construct a Dyson Sphere around the Sun, and trigger **FTL Travel** (prestige) to new star systems carrying permanent **Star-Chart Relics** and **FTL Blueprints**.

## License

**All Rights Reserved** — Copyright © 2026 Rob Garbe. Private/closed-source repository. See [LICENSE](LICENSE).

## Privacy & Monetization

- Zero ads or rewarded video prompts
- Zero in-app purchases (IAP)
- Zero custom backend servers or third-party tracking
- Optional cloud saves & achievements via Google Play Games Services v2 (graceful local-only fallback offline or when Play Console IDs are unconfigured)

## Key v1 Features

- **5-Body Solar System:** Earth (Ore → Alloys → Components → Hulls + Fuel), Moon (Helium-3), Mars (Silica + dust-cooling trade-off), Asteroid Belt (Titanium + zero gravity well), and Europa / Gas Giant (Cryo-Ice / Deuterium + super-cooling & Dyson/FTL fuel).
- **Ring Links & Body Rules:** Neighboring modules boost each other, and every body plays by its own rule. See [`docs/v2-design.md`](docs/v2-design.md).
- **Zero-Stress Factory Loop:** Finite orbital ring slots, soft-throttling Power/Heat budget (amber glow, nothing breaks or dies), 100% dismantle/swap refund, and 1–2 mutually exclusive tech choices per run.
- **Deterministic Offline Progress:** 12-hour cap computed in coarse 1-minute ticks (~720 steps max). Strictly accumulates resources and delivers scheduled cargo — zero auto-upgrades, auto-builds, or auto-decisions — with a crisp "While you were away" summary card.
- **Two-Level Zoom & Play Desktop Ready:** Macro Solar System map ↔ Planet Ring view with colorblind-safe status dot badges, responsive `WindowSizeClass` layouts (Compact / Medium / Expanded), full touch, mouse (hover tooltips, scroll-wheel zoom, right-click quick inspect/upgrade), and keyboard (`Space`, `1`–`5`, `Esc`, `Tab`/Arrows + `Enter`) support.
- **3 Tokenized Themes:** Deep Space Indigo (default), OLED Neon, and NASA Ceramic, paired with centralized `strings.xml` and short-suffix / Scientific number formatting.
- **Subtle Audio & Haptics:** Lightweight procedural SFX and gentle haptics with independent mute toggles in Settings.

## Module Layout

| Module | Purpose |
| :--- | :--- |
| `core-sim` | Pure Kotlin deterministic simulation core (zero Android dependencies) |
| `core-ui` | Jetpack Compose theme tokens, Canvas primitives, colorblind-safe badges |
| `core-platform` | Atomic local JSON persistence, SAF export/import, GPGS v2 adapter + local fallback |
| `app` | Android app shell, adaptive UI, input handling, audio/haptics, Play Desktop manifest |

## Three-Stage Cloud Workflow

1. **Stage 1 — Gemini (Planning Only):** Produces `orbit-foundry-v1-plan.md` and this bootstrap bundle (no implementation game code).
2. **Stage 2 — Antigravity (Gemini 4 Neon Medium):** Bootstraps the empty repository directly onto `main` with the full v1 implementation, docs, guardrails, and workflows.
3. **Stage 3 — Claude (Opus 5.6):** Pulls fresh `main`, creates branch `audit/orbit-foundry-v1`, reviews code/diff, runs GitHub CI + Android emulator matrix tests, pushes fixes to `audit/orbit-foundry-v1`, and opens a PR back to `main` for manual user merge.

## Local Build & Test Commands (JDK 21)

Ensure `toolchainVersion=21` (JDK 21) is installed and active.

```bash
# Headless simulation tests (runs in milliseconds, no Android SDK needed)
./gradlew :core-sim:test

# Full unit tests & static analysis
./gradlew :app:testDebugUnitTest detekt ktlintCheck :app:lintDebug

# Debug APK assembly
./gradlew :app:assembleDebug

# Instrumented tests (requires device or KVM emulator)
./gradlew connectedDebugAndroidTest
```

## Release Signing & GitHub Secrets

Release builds are signed via GitHub Actions (`.github/workflows/release.yml`) using four repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). See [docs/GITHUB_SECRETS_SETUP.md](docs/GITHUB_SECRETS_SETUP.md). Never commit `.jks`, `.keystore`, or `key.properties` files to Git.
