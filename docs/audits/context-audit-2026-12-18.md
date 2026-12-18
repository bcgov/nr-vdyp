# Context audit: nr-vdyp (2026-12-18)

- Auditor: Peter Minter
- Previous audit: none (first audit)
- Scope: CLAUDE.md and area memory files, AGENTS.md, .claude/ (settings, hooks, commands, agents, skills), .mcp.json, docs/conventions/, docs/adr/, docs/specs/, CODEOWNERS, workflows

## Summary

The AI context is in good health overall. Almost every command, class, package, property and path named in `AGENTS.md`, the five module guides and the convention files matches the code. The most important problems are in `.claude/`: the `./mvn` allow rules never match because the repository has no `./mvn` or `mvnw` script at the root. The `.env` deny rules miss the five `.env` files under `backend/`, `batch/` and `frontend/`. The `protect-tests.sh` hook is not wired into any settings file. The `/pre-review` command names a subagent and two files that do not exist, and the `security-reviewer` agent describes an Angular and Spring Boot API stack instead of Vue and Quarkus. Smaller drift sits in the frontend Cypress notes, the testing and security conventions, and the `@RolesAllowed` rule, which the code does not follow for every endpoint. This is the first audit, so there is no earlier report to compare.

## Judgement findings

Severity: high means Claude acts wrongly or a protection does not work; medium means Claude is misled; low means the text is incomplete or duplicated.

| Severity | File | Finding | Evidence | Proposed fix | Decision |
| --- | --- | --- | --- | --- | --- |
| high | `.claude/settings.json` | The deny rules `Read(./.env)` and `Read(./.env.*)` cover only the root. Five secret-bearing files in modules are not covered. | `backend/.env`, `backend/.env.vdypBackend`, `batch/.env`, `batch/.env.vdypBatch`, `frontend/.env`, `frontend/.env.vdypFrontend` exist on disk (ignored by Git). | Change to `Read(./**/.env)` and `Read(./**/.env.*)`. | approved; you apply it (see Settings changes) |
| high | `.claude/settings.json` | The allow rules `Bash(./mvn test:*)`, `Bash(./mvn -q test:*)`, `Bash(./mvn verify:*)`, `Bash(./mvn formatter:format)` and `Bash(./mvn formatter:validate)` never match: there is no `./mvn` or `./mvnw` at the root. The repository uses `mvn`. | `ls mvnw*` finds nothing; `AGENTS.md` and `maven.yml` use `mvn`. | Replace `./mvn` with `mvn` in the five rules. | approved; you apply it (see Settings changes) |
| high | `.claude/settings.json` | The deny rule `Bash(./mvnw deploy:*)` never matches, so `mvn deploy` is not denied. | No root `mvnw`; the module wrappers are `backend/mvnw` and `batch/mvnw`. | Replace with `Bash(mvn deploy:*)` and `Bash(./mvnw deploy:*)` kept for the module wrappers. | approved; you apply it (see Settings changes) |
| high | `.claude/hooks/protect-tests.sh` | The hook is not referenced by any settings file, so it never runs. It also needs `jq`, which Windows machines may not have. | No `hooks` block in `.claude/settings.json`; grep for `protect-tests` finds no reference. | Wire it as a `PreToolUse` hook on `Edit` and `Write`, or delete it. | approved: wire it; you apply it (see Settings changes) |
| medium | `.claude/commands/pre-review.md` | Step 5 uses a `test-quality-reviewer` subagent that does not exist. Step 6 and the output name `docs/conventions/review-checklist.md` and `.github/pull_request_template.md`, which do not exist. The description has no trigger words. | `.claude/agents/` holds only `security-reviewer.md`; both files are missing. | Remove step 5 or add the agent; drop or create the checklist and template references; add triggers to the description. | declined (accepted exception) |
| medium | `.claude/agents/security-reviewer.md` | The prompt describes a "Spring Boot API + Angular SPA" and checks Angular `innerHTML` and `bypassSecurityTrust*`. The API is Quarkus (`backend`), the batch service is Spring Boot, and the SPA is Vue. | `backend/pom.xml:23` (Quarkus 3.33), `frontend/package.json` (Vue 3.5). | Rewrite the stack line; replace the Angular checks with Vue `v-html`, `env` and token storage checks; add Quarkus `@RolesAllowed` and `permitted.paths`. | applied |
| medium | `frontend/AGENTS.md:51-57` | Says `test:unit` runs Cypress with `--browser chrome` and gives a workaround. The script already uses `--browser electron`, so the workaround and the Edge warning are obsolete. | `frontend/package.json:23`. | Delete lines 49-57 except the log-file note on line 58. | applied |
| medium | `docs/conventions/testing.md:10` | Says the frontend integration tests are Cypress e2e in `cypress/e2e`. That folder holds only the ZAP authentication helper. | `frontend/cypress/e2e/zap-business-bceid-auth.cy.ts` is the only file. | State that there are no application e2e tests and what `cypress/e2e` holds. | applied |
| medium | `docs/conventions/api-design.md:109`, `security.md:54` | "Every endpoint declares `@RolesAllowed`." Several do not. | `HelpEndpoint.java:21`, `RootEndpoint.java:19`, `ProjectionEndpoint.java:128` (`/dcsv`), `:239` (`/scsv`), all of `AuthorizationProxyEndpoint.java`. | List the deliberate exceptions in the convention, or add the annotations (code change, separate ticket). | applied: exceptions listed |
| medium | `docs/conventions/security.md:81` | Says CI runs an OWASP ZAP full scan alongside the pull request checks. ZAP runs only weekly and on manual dispatch. | `.github/workflows/zap-full-scan.yml:9-10`. | Say "a weekly scheduled OWASP ZAP full scan, also run manually". | applied |
| low | `backend/AGENTS.md:34` | Lists `ExecutionFolderTemplate.zip` as a resource. It is built at package time from `src/main/resources/template/`. | `backend/pom.xml:471-473`. | Say "`template/` (packaged into `ExecutionFolderTemplate.zip` at build time)". | applied |
| low | `lib/AGENTS.md:44`, `testing.md:34` | `ITDataBased` is listed for FIP, VRI and Forward only; Back has one too. | `lib/vdyp-back/src/test/java/ca/bc/gov/nrs/vdyp/back/integration/ITDataBased.java`. | Add Back. | applied |
| low | `AGENTS.md:67` | The Surefire patterns are the root default only. `backend` adds `Scenario*`; `batch` uses `*Test` and `*Tests`. | `backend/pom.xml:425`, `batch/pom.xml:227-228`. | Add "module guides list the overrides". | applied |
| low | `docs/conventions/vue.md:18-37` | The folder table leaves out `layouts/`, `plugins/`, `router/` and the root `stores/reportingStore.ts`; the stack table leaves out Storybook. | `frontend/src/`, `frontend/package.json:17-18`. | Add the missing rows. | applied |
| low | `docs/conventions/java.md:51,66`, `vue.md:47` | Preferences the code only partly follows: field injection in `HelpEndpoint` and `RootEndpoint`, 4 loggers named `log`, 12 runtime `defineProps({`. | Agent grep counts. | Keep as stated; they are preferences for new code. | no change |
| low | `docs/conventions/*.md` | About 20 rules repeat the module guides almost word for word (for example `testing.md:30` and `lib/AGENTS.md:45`; `vue.md:69-70` and `frontend/AGENTS.md:30`). Two sources drift apart over time. | Also `java.md:42-43` and `lib/AGENTS.md:51-52`; `testing.md:57` and `backend/AGENTS.md:55`; `api-design.md:94` and `batch/AGENTS.md:14`. | Keep the rule in one place and link from the other, at the next edit of each file. | deferred |
| low | `db/AGENTS.md:38-45` | The SQL style section is reference material that fits a `docs/conventions/sql.md` file. | Section content. | Optional move. | deferred |
| info | `AGENTS.md:105`, `lib/AGENTS.md:54-55`, `backend/AGENTS.md:61` | No-op lines (do not edit `target/`, put code in the owning module, keep endpoints thin). | Default behaviour. | Leave; they cost little. | no change |
| info | `.claude/settings.local.json` | Personal file with one-off allow rules for old scratchpad paths. Not tracked by Git. | `.gitignore:266`. | Each developer may prune it; not part of the shared context. | no change |

Outside the context files, the convention check found two code problems, recorded here for follow-up rather than fixed in this audit:

- `backend/src/main/java/ca/bc/gov/nrs/vdyp/backend/clients/VDYPBatchClient.java:45-46` declares `POST /status/{batchJobGUID}`, but `BatchController.java:316` maps `GET`. The method has no callers today, so nothing fails yet.
- `UnhandledExceptionMapper.java:11` returns `e.getMessage()` for every 500 response, which can expose internal text such as SQL errors, contrary to `api-design.md:106`.

## Repeated corrections

The team reported no corrections given to Claude more than once before this audit.

## Accepted exceptions

- `CMD-001` on `AGENTS.md` (`npm run lint`): a false positive. The command sits under "Frontend (run inside `frontend/`)", and `frontend/package.json` defines it.
- `CMD-001` on `.claude/worktrees/**` and `tmp/wt-*/CLAUDE.md`: these are local worktree copies, ignored by Git, not part of the repository.
- `WF-001` (no ADR lint, Claude review or TDD guard workflow): the team has not adopted these workflows.
- `.claude/commands/pre-review.md` (missing `test-quality-reviewer` agent, `review-checklist.md` and pull request template): fix declined by Peter Minter on 2026-12-18. Revisit at the next audit.
- Duplicated rules between `docs/conventions/` and the module guides, and the `db/AGENTS.md` SQL style section: deferred to the next edit of each file.

## Settings changes for you to apply

The deny rules `Edit(**/.claude/settings.json)` stop Claude from editing `.claude/settings.json`, so apply these approved changes by hand.

1. In `permissions.deny`, replace `"Read(./.env)"` and `"Read(./.env.*)"` with `"Read(./**/.env)"` and `"Read(./**/.env.*)"`.
2. In `permissions.allow`, replace the five rules that start with `Bash(./mvn ` with the same rules starting `Bash(mvn `: `Bash(mvn test:*)`, `Bash(mvn -q test:*)`, `Bash(mvn verify:*)`, `Bash(mvn formatter:format)`, `Bash(mvn formatter:validate)`.
3. In `permissions.deny`, add `"Bash(mvn deploy:*)"` next to `"Bash(./mvnw deploy:*)"`.
4. Add a top-level `hooks` block (the hook acts only when `TDD_PHASE=green` and needs `jq` on the path):

   ```json
   "hooks": {
   	"PreToolUse": [
   		{
   			"matcher": "Edit|Write|MultiEdit",
   			"hooks": [
   				{ "type": "command", "command": "bash \"$CLAUDE_PROJECT_DIR/.claude/hooks/protect-tests.sh\"" }
   			]
   		}
   	]
   }
   ```

## Mechanical checks

Generated by `audit.py run --markdown`: 0 error(s), 6 warning(s), 11 info.

| Severity | Check | Path | Finding | Fix |
| --- | --- | --- | --- | --- |
| warn | CMD-001 | `.claude\worktrees\admiring-blackburn-f2219e\CLAUDE.md` | `npm run lint`: no package.json in the repo root. | Correct the command or the folder. |
| warn | CMD-001 | `.claude\worktrees\dreamy-brahmagupta-dbf37f\CLAUDE.md` | `npm run lint`: no package.json in the repo root. | Correct the command or the folder. |
| warn | CMD-001 | `AGENTS.md` | `npm run lint`: no package.json in the repo root. | Correct the command or the folder. |
| warn | CMD-001 | `tmp\wt-1081\CLAUDE.md` | `npm run lint`: no package.json in the repo root. | Correct the command or the folder. |
| warn | CMD-001 | `tmp\wt-decay\CLAUDE.md` | `npm run lint`: no package.json in the repo root. | Correct the command or the folder. |
| warn | OWN-001 | `.github/CODEOWNERS` | No CODEOWNERS file; changes to agent permissions need no lead review. | Add CODEOWNERS covering CLAUDE.md, .claude/, .mcp.json, docs/conventions/ and docs/adr/. |
| info | MEM-006 | `CLAUDE.md` | Root memory loads about 148 lines per session (CLAUDE.md plus @ imports). | Keep imports focused; prefer skills for large reference material. |
| info | SET-006 | `.claude/settings.json` | The Vivid plugin is not enabled for this repo. | Add the vivid-claude-skills marketplace and enable vivid@vivid-claude-skills (see vivid-init's settings template). |
| info | WF-001 | `.github/workflows/adr-lint.yml` | No ADR lint workflow. | Add it from vivid-init's templates if the team wants that check. |
| info | WF-001 | `.github/workflows/claude-review.yml` | No Claude PR review workflow. | Add it from vivid-init's templates if the team wants that check. |
| info | WF-001 | `.github/workflows/tdd-guard.yml` | No TDD guard workflow. | Add it from vivid-init's templates if the team wants that check. |
| info | WF-002 | `.github\workflows\deploy-api-gateway.yml` | 1 action(s) not pinned to a commit SHA: actions/checkout@v6. | Pin third-party actions to full commit SHAs. |
| info | WF-002 | `.github\workflows\liquibase-ddl.yml` | 9 action(s) not pinned to a commit SHA: actions/checkout@v4, cschleiden/replace-tokens@v1.2, docker/build-push-action@v5, docker/login-action@v2, docker/metadata-action@v5, docker/setup-buildx-action@v3, docker/setup-qemu-action@v3, redhat-actions/oc-login@v1. | Pin third-party actions to full commit SHAs. |
| info | WF-002 | `.github\workflows\maven.yml` | 4 action(s) not pinned to a commit SHA: actions/cache@v4, actions/checkout@v4, actions/setup-java@v4. | Pin third-party actions to full commit SHAs. |
| info | WF-002 | `.github\workflows\openshift-deploy-crunchy.yml` | 3 action(s) not pinned to a commit SHA: actions/checkout@v4, cschleiden/replace-tokens@v1.2, redhat-actions/oc-login@v1. | Pin third-party actions to full commit SHAs. |
| info | WF-002 | `.github\workflows\publish-javadoc.yml` | 6 action(s) not pinned to a commit SHA: actions/cache@v4, actions/checkout@v4, actions/configure-pages@v5, actions/deploy-pages@v4, actions/setup-java@v4, actions/upload-pages-artifact@v3. | Pin third-party actions to full commit SHAs. |
| info | WF-002 | `.github\workflows\zap-full-scan.yml` | 2 action(s) not pinned to a commit SHA: actions/checkout@v5. | Pin third-party actions to full commit SHAs. |

<!-- vivid-context-audit:fingerprints ["CMD-001:.claude\\worktrees\\admiring-blackburn-f2219e\\CLAUDE.md:npm run lint", "CMD-001:.claude\\worktrees\\dreamy-brahmagupta-dbf37f\\CLAUDE.md:npm run lint", "CMD-001:AGENTS.md:npm run lint", "CMD-001:tmp\\wt-1081\\CLAUDE.md:npm run lint", "CMD-001:tmp\\wt-decay\\CLAUDE.md:npm run lint", "OWN-001:.github/CODEOWNERS:", "MEM-006:CLAUDE.md:load", "SET-006:.claude/settings.json:", "WF-001:.github/workflows/adr-lint.yml:adr-lint.yml", "WF-001:.github/workflows/claude-review.yml:claude-review.yml", "WF-001:.github/workflows/tdd-guard.yml:tdd-guard.yml", "WF-002:.github\\workflows\\deploy-api-gateway.yml:actions/checkout@v6", "WF-002:.github\\workflows\\liquibase-ddl.yml:actions/checkout@v4,cschleiden/replace-tokens@v1.2,docker/build-push-action@v5,docker/login-action@v2,docker/metadata-action@v5,docker/setup-buildx-action@v3,docker/setup-qemu-action@v3,redhat-actions/oc-login@v1", "WF-002:.github\\workflows\\maven.yml:actions/cache@v4,actions/checkout@v4,actions/setup-java@v4", "WF-002:.github\\workflows\\openshift-deploy-crunchy.yml:actions/checkout@v4,cschleiden/replace-tokens@v1.2,redhat-actions/oc-login@v1", "WF-002:.github\\workflows\\publish-javadoc.yml:actions/cache@v4,actions/checkout@v4,actions/configure-pages@v5,actions/deploy-pages@v4,actions/setup-java@v4,actions/upload-pages-artifact@v3", "WF-002:.github\\workflows\\zap-full-scan.yml:actions/checkout@v5"] -->

## After fixes

- Mechanical checks after fixes: 0 errors, 6 warnings, 11 info (unchanged; no approved fix targets a mechanical finding, and 5 of the 6 warnings are accepted exceptions).
- Judgement findings: 19 in total. 9 applied in this audit, 4 approved for you to apply by hand in `.claude/settings.json`, 1 declined, 2 deferred, 3 left with no change.
- Open: the four settings changes above; `OWN-001` (no CODEOWNERS file); the two code defects (`VDYPBatchClient` status verb and `UnhandledExceptionMapper` message), which need their own ticket.
