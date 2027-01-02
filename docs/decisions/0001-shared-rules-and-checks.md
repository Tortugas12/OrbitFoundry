# 1. Shared agent rules and checks

- Status: accepted
- Decision: use the owner's generic rules and GitHub checks, as used in their other projects, and keep this
  project's own rules in `docs/project-rules.md`.
- Why: several models work here, so GitHub checks the rules instead of trusting them.
- Consequences: branches are named `feat-`, `fix-`, `UI-` or `chore-`, in place of `feat/<slug>`. Releases start
  when `VERSION` changes on `main`, not from a hand-made tag. detekt limits are unchanged and looser than the
  targets in `AGENTS.md`; tightening them needs the owner's agreement.

Update, 2027-01-02: only merging a `release-` branch publishes a release. A version change alone no longer does.
