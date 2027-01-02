# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: 4f57728af085930e49619e17a9cdf22d705a45d6

## Current branch
`chore-agent-rules`: adds the shared rules and checks. No pull request yet.

## Done
- Rules, rule guard, workflows, scripts and documents.

## Next step
- Open a pull request when the owner asks. After that, balance of the whole solar system (`docs/v3-design.md`).

## Known problems and what was not tested
- The rule guard and the release workflow do not run until they are on `main`.
- CI and all three emulators passed on the commit above. Screenshots and full logcat were not reviewed (the cloud
  session could not download them), and animations were not watched.
- `:core-ui:lintDebug` reports 3 `ProduceStateDoesNotAssignValue` errors, at least one a false positive.
  Older than these rules; only `:app:lintDebug` is checked, as before. Fix in its own `fix-` branch.
