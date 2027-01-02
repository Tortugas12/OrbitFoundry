# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: e77f9234422f92a92c4553c613955d06c05578bd

## Current branch
`chore-agent-rules`: adds the shared rules and checks. In a pull request to `main`.

## Done
- Rules, rule guard, workflows, scripts and documents.

## Next step
- After the merge, balance of the whole solar system (`docs/v3-design.md`).

## Known problems and what was not tested
- The rule guard and the release workflow do not run until they are on `main`.
- CI passed on the commit above. The emulator tests run on the pull request. Screenshots and full logcat were not reviewed (the cloud
  session could not download them), and animations were not watched.
- `:core-ui:lintDebug` reports 3 `ProduceStateDoesNotAssignValue` errors, at least one a false positive.
  Older than these rules; only `:app:lintDebug` is checked, as before. Fix in its own `fix-` branch.
