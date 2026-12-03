@AGENTS.md

## Claude Code workflow

- Use `/vdyp-user-manual` for manual edits, screenshot refreshes, and PDF exports. The setup, sign-in, capture and PDF
  steps for people are in `docs/user-manual/CONTRIBUTING.md`. Use `/fix-dependabot` for vulnerability remediation.
- Start in Plan Mode for changes that can affect projection results or span `lib`, `backend`, and `batch`. Identify the
  affected entry points, the VDYP7 reference case if applicable, and the checks that will verify the change.

## Compact Instructions

For an active VDYP investigation, retain the input or fixture, the legacy routine and Java entry point, the first
confirmed output divergence, the files changed, and the checks still pending.
