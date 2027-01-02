#!/usr/bin/env bash
# Every check, the same locally and in CI. Fails if there is nothing to check.
set -euo pipefail
cd "$(dirname "$0")/.."
found=0

has_script() { node -e 'process.exit(require("./package.json").scripts?.[process.argv[1]] ? 0 : 1)' "$1"; }

check_gradle() {
  # Lint runs on the app module only: core-ui has older lint errors, noted in docs/handoff.md.
  local tasks optional wanted=(test detekt :app:lintDebug assembleDebug)
  tasks="$(./gradlew tasks --all -q)"
  for optional in ktlintCheck verifyRoborazziDebug bundleRelease; do
    if grep -qE "(^|:)${optional}( |$)" <<<"$tasks"; then wanted+=("$optional"); fi
  done
  # The simulation has a speed test (12 hours in under 50 ms), so it runs alone before the builds compete with it.
  ./gradlew :core-sim:test --stacktrace
  ./gradlew "${wanted[@]}" --stacktrace
}

check_node() {
  local runner=npm name
  if [ -f bun.lock ] || [ -f bun.lockb ]; then runner=bun; bun install --frozen-lockfile
  elif [ -f pnpm-lock.yaml ]; then runner=pnpm; corepack enable; pnpm install --frozen-lockfile
  elif [ -f yarn.lock ]; then runner=yarn; corepack enable; yarn install --immutable
  else npm ci; fi
  for name in test lint; do
    has_script "$name" || { echo "ERROR: package.json needs a '$name' script"; exit 1; }
  done
  for name in test lint typecheck build; do
    if has_script "$name"; then "$runner" run "$name"; fi
  done
  node -e 'const v = require("./package.json").version, f = require("fs").readFileSync("VERSION", "utf8").trim();
    if (v && v !== f) { console.error(`package.json version ${v} differs from VERSION ${f}`); process.exit(1); }'
}

check_python() {
  if [ -f requirements.txt ]; then python3 -m pip install -q -r requirements.txt; fi
  python3 -m pip install -q pytest ruff
  ruff check .
  python3 -m pytest
}

python3 -m unittest discover -q -s scripts/guard
if [ -f gradlew ]; then found=1; check_gradle; fi
if [ -f package.json ]; then found=1; check_node; fi
if [ -f pyproject.toml ] || [ -f requirements.txt ]; then found=1; check_python; fi
# Project-specific checks, or stacks not covered above.
if [ -f scripts/check.local.sh ]; then found=1; bash scripts/check.local.sh; fi

if [ "$found" -eq 0 ]; then
  echo "ERROR: no project checks found. Add scripts/check.local.sh."
  exit 1
fi
echo "All checks passed."
