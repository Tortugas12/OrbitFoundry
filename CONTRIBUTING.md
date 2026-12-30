# Contributing to Orbit Foundry

This is a private, closed-source repository managed under a strict three-stage cloud workflow.

## Branch Naming

Only use these standardized branch names (matched by GitHub Actions CI):

- `main` — stable production line (initial v1 bootstrap lands directly here; all subsequent changes enter via PR).
- `feat/<slug>` — new features or planned vertical slices.
- `fix/<slug>` — targeted bug fixes.
- `audit/<slug>` — Stage 3 review, QA, emulator test fixes, and audit remediation (e.g., `audit/orbit-foundry-v1`).
- `chore/<slug>` — dependency bumps, CI maintenance, docs, or tooling hygiene.

## Workflow & Pull Request Rules

1. Always start from a fresh copy of `main`:
   `git fetch origin && git checkout main && git pull --ff-only origin main`
2. **Post-bootstrap rule:** Open a Pull Request targeting `main`. Never force-push or bypass CI on `main`.
3. **Never auto-merge:** Final merge to `main` is performed manually by the repository owner only after CI is green and review sign-off is posted.
4. Keep commits focused and never run `git add -A` when build outputs, `.cxx/`, `test_artifacts/`, or `*-bundle.zip` files exist.

## Protected Paths

Do not weaken, suppress, or casually modify:

- `config/detekt/detekt.yml`
- `.editorconfig`
- `LICENSE`, `SECURITY.md`
- `.github/workflows/release.yml`
- Existing passing test assertions (update tests only for intentional, approved contract changes and explain why in the PR).

## Code Quality Rules

- **Zero `@Suppress` or `@SuppressLint`** annotations to silence warnings or Detekt/lint rules.
- Fix root causes cleanly (decompose methods, tighten types, fix state handling).
- Read [AGENTS.md](AGENTS.md) before making any code or UI changes.
