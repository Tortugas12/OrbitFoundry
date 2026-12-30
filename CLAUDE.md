# CLAUDE.md

Read **[AGENTS.md](AGENTS.md)** first — it is the single source of truth for architecture, quality gates, Compose/UI trap checks, Play Desktop manifest rules, offline progress invariants, and protected paths.

## Stage 3 Audit & CI Instructions (Opus 5.6)

1. Start from a fresh `main`: `git fetch origin && git checkout main && git pull --ff-only origin main`.
2. Create branch `audit/orbit-foundry-v1` from `main`.
3. Do **not** assume Google Drive access — use `orbit-foundry-v1-plan.md`, `AGENTS.md`, and the codebase in this repository as your full specification.
4. Inspect the entire codebase against `AGENTS.md` and `orbit-foundry-v1-plan.md`, including:
   - `core-sim` purity (zero Android / wall-clock imports, deterministic seeded RNG)
   - `BalanceSimTest` (no deadlocks, soft-throttle floor, 12h cap, 1-min offline vs. online parity, `< 50 ms` for 720 ticks)
   - Zero `@Suppress` / `@SuppressLint` and zero weakened Detekt/ktlint/lint rules
   - Compose/UI traps (`widthIn`/`heightIn` before `fillMax*`, `rememberUpdatedState` in effects, overlay clearance, centralized `strings.xml`, colorblind-safe badges, 3-theme & Settings parity)
   - Play Desktop manifest flags & mouse/keyboard/touch input support
   - GPGS v2 graceful local fallback, atomic JSON persistence, and SAF export/import
5. Run GitHub Actions CI (`ci.yml`) and the hardware-accelerated Android emulator matrix (`emulator-tests.yml` — phone portrait, tablet, desktop resizable window).
6. Push fixes for **all** bugs, lint findings, or test failures directly to `audit/orbit-foundry-v1`. Stop and comment only if a fix contradicts `orbit-foundry-v1-plan.md` or requires modifying a protected path.
7. Open a Pull Request from `audit/orbit-foundry-v1` targeting `main` with a concise summary of findings, fixes pushed, and CI/emulator results. **Do NOT merge** — leave final merge to the repository owner after CI is green and sign-off is posted.
