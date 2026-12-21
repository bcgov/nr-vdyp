---
description: Draft a Jira RFC description of every change and affected component in a VDYP release
argument-hint: <version> [previous-tag] [target-ref]
---

Draft the RFC description for VDYP release `$1` from the changes between the previous release
(`$2`, default: the latest stable tag that is an ancestor of the target) and the target ref
(`$3`, default: `origin/release/$1` if it exists, otherwise `origin/main`). Run
`git fetch --tags origin` first. If `$1` is empty, ask for the version.

1. State the previous tag and the target ref, each with its 12-character SHA.
2. List every non-merge commit in the range. Group the commits by Jira key (`VDYP-nnnn`), and
   describe each commit that has no key in plain words.
3. For each area, read the diff and record what changed for the user:
    - `frontend/src`: the screen, and the exact labels and tooltips from `constants/message.ts`.
    - `db/liquibase`: each new changeset ID, table and column, and the feature that reads it.
    - `lib`: fixes, stated as outcomes, and any change to projection results.
    - `backend`, `batch`: performance, chunking, transaction, logging and output changes.
    - `charts`: resource, autoscaling and environment variable changes, per values file.
    - `nats`: changes to existing stream or consumer definitions.
    - `.github/workflows`: pipeline changes, and new `vars.*` or `secrets.*` in `.deployer.yml`.
    - `log-exporter` and any other image source.
4. Fill @docs/templates/rfc-description.jira. Replace every `[[...]]` placeholder and remove the
   guidance text. List each new column under the user interface feature it supports.
5. Check that every Jira key from step 2 appears in the draft, and add any that are missing.
6. Check that the root `pom.xml` version on the target ref equals `$1`.

Rules: Write in formal language and the active voice. Do not use contractions, em dashes, slang or
emojis. Use the terms in @docs/domain/glossary.md. Do not invent effects or measurements: write
`[CONFIRM: <question>]` instead.

Output: the description in one fenced code block.
Then list the `[CONFIRM]` items, the commits without a Jira key, and the result of the `pom.xml`
check. Do not modify repository files.
