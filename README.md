# Orbit Foundry

**Orbit Foundry** is a relaxing, ad-free casual factory and incremental game for Android (`com.orbitfoundry.app`), designed for phones, tablets, and Googlebook / Google Play Desktop.

You start on Earth with no way into space, build a factory district by district, and work your way outward: to the Moon, to the other planets, and one day to a Dyson Sphere that takes you somewhere else entirely. The design is in [`docs/v3-design.md`](docs/v3-design.md).

> **Being rebuilt.** The new Earth is playable. Rockets, the Moon and everything beyond return step by step, so this version is not meant for the store yet.

## License

**All Rights Reserved** — Copyright © 2026 Rob Garbe. Private/closed-source repository. See [LICENSE](LICENSE).

## Privacy & Monetization

- Zero ads or rewarded video prompts
- Zero in-app purchases (IAP)
- Zero custom backend servers or third-party tracking
- Optional cloud saves & achievements via Google Play Games Services v2 (graceful local-only fallback offline or when Play Console IDs are unconfigured)

## Features

- **Districts:** Each has its own ground, its own heat and buildings that do better there. Any building may stand anywhere.
- **Nothing to regret:** Moving is free, swapping and dismantling give everything back, and a poor setup only runs slower.
- **Honest numbers:** Every button shows what it would really change, and one goal pill points to the next step.
- **Deterministic offline progress:** Up to 12 hours in 1-minute ticks. Nothing is built, spent or decided for you.
- **Phones, tablets and desktop:** One scene that fills any window, with touch, mouse (hover, wheel, right-click to upgrade) and keyboard (`Space`, `C`, `Esc`, `Tab`/Arrows + `Enter`) support.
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
