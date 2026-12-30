# GitHub Secrets Setup — Orbit Foundry Release Signing

This guide explains how to configure the four GitHub Actions repository secrets required by `.github/workflows/release.yml` without committing or exposing any credentials.

## Where the Private Secrets Live

Your dedicated PKCS12 Android release keystore and copy-ready secret values are backed up privately on Google Drive:

- **Folder:** `AI Dev/Projects/OrbitFoundry/Secrets/`
- **Files:**
  - `orbit-foundry-release.jks` (PKCS12, RSA 4096, 10,000-day validity, alias `orbit-foundry-release`)
  - `orbit-foundry-github-secrets.txt` (exact values for the 4 secrets below)

> **Never** upload these files to GitHub, commit them to the repository, or paste their values into pull requests, issues, or chat logs.

## Required Repository Secrets

Open your GitHub repository → **Settings** → **Secrets and variables** → **Actions** → **New repository secret**, and add all four entries exactly as named in `orbit-foundry-github-secrets.txt`:

1. `KEYSTORE_BASE64` — single-line Base64 encoding of `orbit-foundry-release.jks`
2. `KEYSTORE_PASSWORD` — keystore store password
3. `KEY_ALIAS` — key alias (`orbit-foundry-release`)
4. `KEY_PASSWORD` — key password

## Verifying the Workflow

Once all four secrets are saved:

1. Go to **Actions** → **Release** → **Run workflow** (or push a `v*` tag such as `v1.0.0`).
2. Confirm the workflow passes secret validation, builds both the signed `.aab` and `.apk`, deletes the temporary keystore from `$RUNNER_TEMP`, and uploads the release artifacts.

## Gradle Signing Integration Note

In `app/build.gradle.kts`, configure `signingConfigs.create("release")` to read environment variables injected by `release.yml`:

- `RELEASE_KEYSTORE_PATH`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

When those environment variables are absent (local debug builds or headless CI), gracefully skip release signing so `:app:assembleDebug` and unit tests work with zero secret setup.
