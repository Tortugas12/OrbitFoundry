# Testing

## Run the checks
With JDK 21 and the Android SDK installed:

| Command | What it checks |
|---|---|
| `scripts/check.sh` | Everything CI runs: guard tests, unit tests, detekt, ktlint, lint, debug and release builds |
| `scripts/emulator.sh` | Instrumented tests on a connected phone or emulator, then the log for crashes and freezes |
| `python3 -m unittest discover -s scripts/guard` | The rule guard itself |

## What GitHub runs
| Workflow | When | What it does |
|---|---|---|
| CI (`verify`, `secrets`) | Pushes to `main` and work branches | `scripts/check.sh`, and a scan for committed keys |
| Emulator Tests (`emulator`) | Pull requests into `main`, or by hand | Phone, tablet and desktop emulators |
| Rule guard (`guard`) | Pull requests into `main`, once it is on `main` | Branch name, version, documents, tests, protected files |
| Release | A `release-` pull request is merged | Tags `v<VERSION>` and publishes a GitHub release |

A push that only changes documentation, on top of a commit that passed, skips the long checks in `verify`.
Emulators run with animations off, so they cannot judge motion.

## Releases
Signing needs the four secrets in [GITHUB_SECRETS_SETUP.md](GITHUB_SECRETS_SETUP.md). The release fails without them.
The repository is public, so releases are public too.

## Settings only the owner can change
- Protect `main`: require a pull request, an up-to-date branch, and the `verify`, `secrets`, `guard` and `emulator`
  checks. Without this nothing blocks a merge.
- Create the labels `test-change-approved` and `guard-change-approved`. Only the owner adds them.

## Test builds on pull requests

The **Test APK** check uploads `test-apk-pr-<number>` (debug) and `signed-apk-pr-<number>` (signed release, installs
over a published release). The signed one needs the release signing secrets.

Pull requests that only change docs, rules or other workflows skip the emulators, and `emulator` still passes.

## Screen pictures

Unit tests draw every screen on five window sizes. See `docs/ui-review.md`.
Changes only to tests that run without an emulator (`src/test`, `src/testDebug`) skip them too.
