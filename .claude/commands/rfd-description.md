---
description: Draft a Jira RFD description with the runbook steps to deploy a VDYP release to TEST or PROD
argument-hint: <version> <test|prod> [rc-number] [rfc-key]
---
Draft the Request for Deployment (RFD) description for deploying VDYP `$ARGUMENTS`, in Jira wiki
markup, following @docs/templates/rfd-description.jira and the procedure in
@docs/deployment-runbook.md.

## Arguments

- First argument: the release version, for example `1.3.1`. Required.
- Second argument: the target environment, `test` or `prod`. Required. Ask for any required
  argument that is missing. This command does not cover `dev`, because the pipeline deploys dev on
  its own.
- Third argument: the release candidate number. Default: one more than the highest existing
  `<version>-rc.N` tag for `test`. For `prod`, use the most recent candidate, since that is the one
  accepted on TEST.
- Fourth argument: the RFC key or link. The command reads it for the Verification lines. Write
  `[CONFIRM: RFC link]` wherever the RFC is needed and the argument is not given.

## Gather the facts

1. Run `git fetch --tags origin`. Find the source commit:
   - **TEST:** the merge commit of `release/<version>` on `origin/main`, or the head of
     `origin/main` if there is no such merge.
   - **PROD:** the commit of the accepted candidate tag. The stable release must use this same
     commit.

   Report the 12-character SHA.
2. Set the release tag:
   - **TEST:** `<version>-rc.<n>`
   - **PROD:** `<version>`
3. Find the version currently in the environment. Use the most recent tag for that environment:
   an `-rc.` tag for TEST, or a stable tag for PROD. This is the rollback target. Report its
   12-character SHA.
4. Compare the rollback target with the source commit:
   - **Database:** list the new changesets in `db/liquibase/*-changelog.json`. Read their SQL, and
     decide whether the previous version can still start against the new schema. Added nullable
     or defaulted columns and new tables are compatible. Dropped or renamed columns, and new
     NOT NULL columns without defaults, are not.
   - **NATS:** check `nats/` for changes to existing stream or consumer definitions.
   - **Configuration:** check `.github/workflows/.deployer.yml` for new `vars.*` or `secrets.*`.
5. Check that the environments match:
   - **Chart values:** compare the keys set in `charts/app/values-dev.yaml` with those in
     `values-test.yaml` and `values-prod.yaml`. List each key that is set in dev but missing from
     test or prod. Values that differ on purpose, such as hosts, replicas and namespaces, are not
     findings.
   - **GitHub environments:** compare the names from `gh variable list --env <env>` and
     `gh secret list --env <env>` for `dev`, `test` and `prod`. Compare names only. Never read or
     print secret values. If `gh` cannot list them, mark this check `[CONFIRM: ...]`.
6. Decide whether this is the first candidate for the version. It is the first candidate when no
   `<version>-rc.N` tag exists and `origin/release/<version>` has not been merged. Only the first
   candidate keeps the steps that create the release branch and update `pom.xml`. If those steps
   are already done, remove them and report it.
7. Check the root `pom.xml` version on the source commit. Run
   `gh run list --workflow maven.yml --commit <full-sha>` and
   `gh run list --workflow build-images.yml --commit <full-sha>` to report CI and image build
   status. If `gh` is not available, mark these items `[CONFIRM: ...]`.

## Write the description

- Follow the template's section order. Keep every runbook and workflow link exactly as the
  template gives it. Check each runbook anchor against the current headings in
  `docs/deployment-runbook.md`, and update any anchor whose heading has changed.
- Keep only the variant for the target environment wherever the template offers
  `TEST: ... | PROD: ...`. Remove the "PROD only" lines for TEST, and the "First candidate only"
  markers (or the steps they mark, as step 6 decides).
- Report each mismatch from step 5 as a finding at the end. Keep the parity checks in the
  description as written.
- Fill "Data notes" with one line for each new column or table that is empty or zero for existing
  records. Remove the section when there is none.
- Keep the first rollback step, which limits rollback to a successful deployment with a blocking
  issue found during verification.
- Remove the steps that do not apply. For example, remove the Liquibase step when there are no
  changesets, and the NATS step when no definitions changed. Then renumber the steps.
- For TEST, the "Previous version in TEST" row and the rollback target are the previous candidate
  or release deployed to TEST.
- In Verification, add one checkable line for each user-visible change. Take these from the RFC
  if one is given, otherwise from the commit range.
- Write in formal language and the active voice. Do not use contractions, em dashes, slang or emojis.

## Output

Write the description to a `.jira` file in the scratchpad directory, and also show it in one fenced
code block so that it can be copied. Then list:
- any `[CONFIRM: ...]` items
- any failed checks: the `pom.xml` version, CI status, missing images, chart value mismatches, or
  missing GitHub environment variables or secrets
