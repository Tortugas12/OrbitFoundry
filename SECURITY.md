# Security Policy

## Repository Status

`Tortugas12/OrbitFoundry` is a **private, closed-source repository** (All Rights Reserved, Copyright © 2026 Rob Garbe).

## Secrets & Signing Keystore Hygiene

- The Android release signing keystore (`orbit-foundry-release.jks`) and its credentials are stored strictly in private backup storage (`AI Dev/Projects/OrbitFoundry/Secrets/` on Google Drive) and configured as GitHub Actions repository secrets:
  - `KEYSTORE_BASE64`
  - `KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`
- **NEVER** commit `.jks`, `.keystore`, `key.properties`, `local.properties`, OAuth secrets, or base64-encoded keystores to Git.
- **NEVER** paste secret values into issues, pull requests, commit messages, logs, or chat transcripts.
- In CI (`release.yml`), the decoded keystore is written to `$RUNNER_TEMP` (outside the repository checkout) and deleted in an `always()` cleanup step.

## Data & Privacy Architecture

- Orbit Foundry collects no personal telemetry, displays no ads, and operates no dedicated backend server.
- Local saves use atomic write-to-temp + rename under app-private storage, with optional user-initiated JSON export/import via Android Storage Access Framework.
- Optional cloud saves use Google Play Games Services v2 Snapshots directly between the player's device and Google Play Services.

## Reporting a Security Issue

If you discover a security vulnerability, exposed secret, or accidental credential commit:

1. **Do not** open a public issue or include secret values in the report.
2. Contact the repository owner (**Rob Garbe**, `srob.garbe@gmail.com`) directly.
3. If any signing key or secret is suspected compromised, rotate the affected credential immediately via GitHub Settings → Secrets and variables → Actions and notify the owner regarding Play App Signing upload-key reset procedures.
