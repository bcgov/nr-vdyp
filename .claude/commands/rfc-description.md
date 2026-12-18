---
description: Draft a Jira RFC description that covers every change and affected component in a VDYP release
argument-hint: <version> [previous-tag] [target-ref]
---
Draft the Request for Change (RFC) description for VDYP release `$ARGUMENTS`, in Jira wiki
markup, following @docs/templates/rfc-description.jira.

## Arguments

- First argument: the release version, for example `1.3.1`. Required. Ask for it if it is missing.
- Second argument: the previous release tag to compare from. Default: the most recent stable tag
  (no `-rc.`) that is an ancestor of the target ref.
- Third argument: the ref the release is cut from. Default: `origin/main`, or
  `origin/release/<version>` when that branch exists.

## Gather the changes

1. Run `git fetch --tags origin` and resolve the previous tag and the target ref. State both,
   with their commits, before you continue.
2. List every commit in the range with `git log --no-merges --format='%h %s' <prev>..<target>`.
   Read every commit, not only the first page. Group commits by Jira key (`VDYP-nnnn`). For a
   commit without a key, use its merge PR title or describe it in plain words.
3. Find what each change does for the user, not only which files it touched:
   - **Frontend:** `git diff <prev> <target> -- frontend/src`. Read the added user-facing text in
     `frontend/src/constants/message.ts` and `constants.ts`, and the changed views and components,
     to name the screen and the exact labels and tooltips.
   - **Database:** read the new changesets in `db/liquibase/*-changelog.json` and their SQL scripts.
     For each new table or column, find the backend entity, model and service code and the frontend
     code that reads it, and name the user-visible feature it supports. Use the column comments.
   - **Projection library (`lib/`):** describe fixes as outcomes (what now projects or reports
     correctly). Note any change to projection results.
   - **Backend and batch:** performance, transaction, chunking, logging and output file changes.
   - **Charts:** `git diff <prev> <target> -- charts`. Record the resource, autoscaling and
     environment variable changes. If the values differ by environment, give each environment's
     values. Otherwise write `values-<environment>.yaml`.
   - **NATS:** `git diff <prev> <target> -- nats`. Existing streams and consumers are not updated by a
     deployment, so call out any change to an existing definition.
   - **Workflows and configuration:** `git diff <prev> <target> -- .github/workflows`. List any new
     `vars.*` or `secrets.*` that `.deployer.yml` reads, since a missing value does not fail the
     deployment.
   - **Other images:** `log-exporter/` and anything else that builds an image.
4. Check the root `pom.xml` version on the target ref. If it does not equal the release version,
   report this at the end. Do not put it in the description.

## Write the description

- Follow the template's section order and headings. Fill every `[[...]]` placeholder and remove
  every guidance line. Remove a subsection that has no content, unless the template says to
  state "None".
- Under "User interface changes", give each new database column as a sub-bullet of the feature
  it supports.
- Put every Jira key in the range somewhere in the description. Before you finish, compare the list
  of keys found in step 2 with the keys in the draft and add any that are missing.
- Write in formal language and the active voice. Do not use contractions, em dashes, slang or emojis.
  Use the terms in @docs/domain/glossary.md.
- Do not invent effects or measurements. If a commit's effect is unclear, write
  `[CONFIRM: <question>]` in its place.

## Output

Write the description to a `.jira` file in the scratchpad directory, and also show it in one fenced
code block so that it can be copied. Then list:
- any `[CONFIRM: ...]` items
- commits that did not map to a Jira key
- the `pom.xml` version check result
