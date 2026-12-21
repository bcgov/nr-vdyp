---
description: Draft a Jira RFD description with the runbook steps to deploy a VDYP release to TEST or PROD
argument-hint: <version> <test|prod> [rc-number] [rfc-key]
---
Draft the RFD description for deploying VDYP `$1` to `$2`, following
@docs/deployment-runbook.md. If `$1` or `$2` is empty, ask for it. `$2` must be `test` or `prod`.
Run `git fetch --tags origin` first.

1. Set the release facts:
   - Release tag: `$1-rc.$3` for TEST. If `$3` is empty, use one more than the highest existing
     rc number. For PROD, the tag is `$1`.
   - Source commit: for TEST, the merge commit of `release/$1` on `origin/main`, otherwise the head
     of `origin/main`. For PROD, the commit of the latest `$1-rc.N` tag.
   - Rollback target: the latest `-rc.` tag before this release for TEST, or the latest stable tag
     for PROD.

   Give each commit as a 12-character SHA.
2. Compare the rollback target with the source commit:
   - `db/liquibase`: the new changeset IDs. Decide whether the previous version still starts on the
     new schema. Added nullable or defaulted columns and new tables are compatible. Dropped or
     renamed columns, and NOT NULL columns without defaults, are not.
   - `nats`: changes to existing definitions, which need a manual update.
   - `.github/workflows/.deployer.yml`: new `vars.*` or `secrets.*`.
3. Check parity:
   - Every key set in `charts/app/values-dev.yaml` is also set in `values-test.yaml` and
     `values-prod.yaml`.
   - The variable and secret names in the `dev`, `test` and `prod` GitHub environments match.
     Use `gh variable list --env <env>` and `gh secret list --env <env>`. Never print secret
     values.
4. Check readiness:
   - The root `pom.xml` version on the source commit equals `$1`.
   - The latest `maven.yml` and `build-images.yml` runs for the source commit passed
     (`gh run list --workflow <file> --commit <full-sha>`).
   - The first candidate is the case where no `$1-rc.N` tag exists and `release/$1` has not been
     merged.
5. Fill @docs/templates/rfd-description.jira:
   - Keep only the `$2` variant of each `TEST: ... | PROD: ...` choice.
   - Keep the "First candidate only" steps only for the first candidate, and remove the markers.
   - Remove the Liquibase and NATS steps when they do not apply, and renumber the steps.
   - Keep every runbook and workflow link as given. Check each anchor against the runbook headings.
   - Add one Verification line for each user-visible change in `$4`, or in the commit range when
     `$4` is not given.
   - Add one Data notes line for each new field that is empty or zero for existing records.

Rules: Write in formal language and the active voice. Do not use contractions, em dashes, slang or
emojis. Write `[CONFIRM: <question>]` for anything that you cannot determine, including any check
where `gh` is unavailable.

Output: the description in one fenced code block.
Then list the `[CONFIRM]` items, and each failed check from steps 3 and 4 (marked blocker or
should-fix). Do not modify repository files and do not run any workflow.
