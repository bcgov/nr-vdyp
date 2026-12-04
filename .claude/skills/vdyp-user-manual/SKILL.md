---
name: vdyp-user-manual
description: Generate, refresh or export the VDYP user manual for standard web application users. The manual is Markdown chapters in docs/user-manual/, illustrated with screenshots captured automatically from the local Docker Compose stack, and published as a PDF built from the chapters. Use this skill whenever the user asks to write, create, generate, update, refresh, check or export the VDYP user manual or user guide, to recapture or update its screenshots, or to build or rebuild its PDF, even if they do not name the skill.
---

# VDYP user manual

This skill writes and maintains the user manual for standard users of the VDYP web application, from the VDYP8 code base and the documentation in this repository. It has three operations:

| Operation | Use it when | What it does |
| --- | --- | --- |
| **generate** | No manual exists, or the user asks to write it again from nothing | Reads every source, captures every screenshot, writes every chapter, builds the PDF |
| **refresh** | A manual exists and the application may have changed | Finds the sources that changed, recaptures the screenshots, updates only the sections and images that drifted, builds the PDF if anything changed |
| **pdf** | The user only wants the PDF rebuilt | Builds the PDF from the committed chapters and images |

If the user does not say which operation, use refresh when `docs/user-manual/manual-state.json` exists, and generate otherwise. Only generate creates that file, so the scaffold (the index and the manifest, without chapters) leads to generate. Before generate replaces existing chapters, ask the user to confirm.

## Rules that always apply

- **Audience.** Standard users of the VDYP web application: forestry analysts and inventory and timber supply users who are not developers. Do not document administrator features, screens or roles, with the one exception in `references/chapters.md` (projections cancelled by an administrator).
- **Sources.** Read only the VDYP8 code base and the documentation in this repository, in the order given in `references/sources.md`. Do not use, cite or link to VDYP7 documentation.
- **Confirmed behaviour only.** Describe only what the code confirms. Record anything unconfirmed, or any conflict between sources, as an open item (see "Open items") instead of guessing.
- **Style and terms.** Follow `references/style.md`. Use the terms in `docs/domain/glossary.md`.
- **Screenshots come only from the capture.** Every image in the manual is listed in `docs/user-manual/screenshots.json` and written by `npm run docs:screenshots`. Never add, edit or crop an image by hand.
- **Credentials.** Never ask for, read, type or store the sign-in credentials, and never read `frontend/scripts/user-manual/.auth/`. Only the user signs in, by running `npm run docs:login` in their own terminal and typing the credentials at its prompts. The capture never uses any host other than the local stack.
- **Application code.** Do not change application behaviour or text that users see. The only application change allowed is adding a `data-testid` attribute that a capture needs; the `vdyp-ui` image must then be rebuilt (see "Before capturing").
- **Git.** Do not commit or push unless the user asks. When the user asks for a commit message, include the Jira key the user gives (for example `VDYP-1511`).

## Files

| Path | Contents |
| --- | --- |
| `docs/user-manual/README.md` | The index. Its `## Contents` list sets the chapter order, and must match the chapter file names. |
| `docs/user-manual/NN-name.md` | One chapter per file, numbered in reading order (`01-introduction.md`). The templates are in `references/chapters.md`. |
| `docs/user-manual/images/` | Screenshots, written only by the capture. |
| `docs/user-manual/screenshots.json` | The screenshot manifest (schema: `screenshots.schema.json`). Each entry names the image, the workflow script that captures it, the chapter that shows it, its description and what to capture. |
| `docs/user-manual/open-items.md` | Open items. Not a chapter, and not in the PDF. |
| `docs/user-manual/CONTRIBUTING.md` | The guide for people: setup, sign-in, capture, editing and the PDF build. Not a chapter, and not in the PDF. Keep it in step when a command, script option or rule in this skill changes. |
| `docs/user-manual/manual-state.json` | The commit whose sources the manual was last checked against. Refresh starts from it. |
| `docs/user-manual/vdyp-user-manual.pdf` | The PDF. It is committed. |
| `frontend/scripts/user-manual/` | The sign-in, preflight, seeding and capture scripts. `workflows/<name>.mjs` holds one script per workflow. `stack.mjs` lists the sources of each stack image and the paths whose change calls for a capture. |
| `frontend/scripts/build-manual-pdf.mjs` | The PDF build. |
| `.claude/skills/vdyp-user-manual/scripts/check-manual.mjs` | The structural and term checks (see "Checks"). |
| `.claude/skills/vdyp-user-manual/scripts/changed-sources.mjs` | The baseline, changed sources, affected chapters, whether a capture is needed, and open items for refresh (see "Refresh"). |

## Commands

Run these in `frontend/`. In Windows PowerShell, `npm run x -- --option` drops the `--`, so call `node` directly when a script needs options.

| Command | What it does |
| --- | --- |
| `npm run docs:login` | Signs in and saves the browser session. **Only the user runs this**, in their own terminal. It asks for the Business BCeID user name and password (the password is not shown), unless `USER_MANUAL_BCEID_USERNAME` and `USER_MANUAL_BCEID_PASSWORD` are set. Never run it yourself, and never type into its prompts. |
| `npm run docs:doctor` | The preflight. Checks the stack containers, whether each image may be older than its sources, the saved session, the UI settings and the sample projections, all in one run, and prints the fix for each problem. Changes nothing. Takes seconds. |
| `npm run docs:seed` | Deletes the sample projections and creates them again through the UI. The sample runs run at the same time, and the seeding waits for them at the end. |
| `node scripts/user-manual/seed.mjs --missing` | Keeps the samples that are ready, and deletes and creates again only the others. |
| `npm run docs:screenshots` | Captures every workflow, copies the images to `docs/user-manual/images/`, reports new, changed and unchanged images, and checks that the manifest, images and chapters agree. |
| `node scripts/user-manual/screenshots.mjs --workflow <name>` | Captures one workflow. Repeat `--workflow` for more. |
| `npm run docs:screenshots:check` | Only checks that the manifest, images and chapters agree. |
| `npm run docs:pdf` | Builds `docs/user-manual/vdyp-user-manual.pdf`. |

A full capture takes several minutes; run it in the background and wait for it to finish.

## Before capturing

Run `npm run docs:doctor` in `frontend/` **first**, before any rebuild, seeding or capture, and act on each problem it prints, in this order:

1. **Session.** When it reports that the saved sign-in session has expired or is missing, ask the user to run `npm run docs:login` in `frontend/`, in their own terminal. Ask straight away: the user can sign in while a rebuild runs. Continue with steps that need the session when the user says they have signed in. The capture and the seeding stop with the same message when the session expires part-way.
2. **Stack.** When it reports containers that are not running, start the stack with the command it prints:

   ```
   docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.user-manual.yml up -d
   ```

3. **Images.** The `vdyp-ui`, `vdyp-backend` and `vdyp-batch` images are built from the working tree, so an image older than a source change shows older behaviour in the screenshots and the sample results. The preflight lists the source files written or deleted since each image was built (the sources of each image are in `frontend/scripts/user-manual/stack.mjs`). A file saved again with the same content also counts, so tell the user which images may be stale and which files it names, and ask before rebuilding. `docker-compose.user-manual.yml` builds `vdyp-backend` and `vdyp-batch` as JVM images from `user-manual.Dockerfile`, not as the native images production uses, so a rebuild of both takes about a minute and a half, against about ten minutes for the native images. Rebuild only those services, in the background, with the command it prints:

   ```
   docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.user-manual.yml up -d --build --no-deps <services>
   ```

   After rebuilding `vdyp-backend` or `vdyp-batch`, run `npm run docs:seed` so that the sample projections are run again by the current code. When the user declines a rebuild, record a `Review` open item that names the stale images and the screenshots that show projection results.
4. **UI settings.** When it reports a missing UI setting, recreate `vdyp-ui` with the command it prints.
5. **Sample projections.** When it reports samples that are not ready, run `node scripts/user-manual/seed.mjs --missing`, which creates only those samples; after a `vdyp-backend` or `vdyp-batch` rebuild, run `npm run docs:seed` instead, so that the current code runs every sample. When it reports projections that are not samples, stop and ask the user: they belong to the user, and only the user decides whether to delete them.

Run `npm run docs:doctor` again after fixing, until it prints "Ready to seed and capture". The capture repeats the session, UI settings and sample checks: when it reports "The sample projections are not ready", run `node scripts/user-manual/seed.mjs --missing`, then capture again.

## Open items

Record each unconfirmed behaviour, conflict between sources, possible defect, screenshot that needs review, and glossary gap in `docs/user-manual/open-items.md`:

```markdown
# User manual open items

Items found while writing the manual. They are not part of the manual or the PDF.

| ID | Kind | Chapter | Item | Evidence | Status |
| --- | --- | --- | --- | --- | --- |
| OI-001 | Conflict | 05 | Finishing Age: the frontend accepts 1 to 1200, the backend 1 to 2000. The manual states the frontend range. | `frontend/src/constants/constants.ts`, `ProjectionRequestParametersValidator.java` | Open |
```

- **Kind** is one of: `Unconfirmed` (the code does not confirm a behaviour), `Conflict` (two sources disagree; the manual follows the higher source in `references/sources.md`), `Defect` (the code looks wrong; the fix belongs to another ticket), `Review` (a section or screenshot needs a person to check it), `Glossary` (a term is missing from, or only inferred in, `docs/domain/glossary.md`).
- **Evidence** names the source files, without line numbers.
- **Status** is `Open`, or `Resolved YYYY-MM-DD: <how>`. Never delete a row or reuse an ID.
- In the chapter, mark the place an open item affects with an HTML comment, `<!-- open-item: OI-001 -->`. Do not write "TBD", "unknown" or similar text that readers see. The PDF does not show comments.
- When generate starts with no open items file, add the conflicts and defects listed under "Known conflicts" in `references/sources.md` that still apply.

## Generate

1. **Read the sources** in the order of `references/sources.md`. Record the full commit ID of `HEAD`. If `git status` shows uncommitted changes to any source path, tell the user that the manual will describe the working tree, not the commit.
2. **Capture the screenshots.** Complete "Before capturing" (run `npm run docs:doctor` first), then run `npm run docs:screenshots`. Handle any screenshot it did not capture as described in "When a screenshot is not captured".
3. **Write the chapters** from the templates in `references/chapters.md`, following `references/style.md`:
   - Use only screenshots in the manifest. Use the manifest `description` as the image alternative text, which the PDF shows as the caption.
   - Each screenshot belongs to the chapter its manifest entry names. To show a screenshot in another chapter, change the entry's `chapter` field.
   - If a chapter needs a screenshot that the manifest does not have, add a manifest entry and a capture step to the workflow script in `frontend/scripts/user-manual/workflows/`, and capture again. Tell the user which entries you added.
   - The chapters may be written in parallel, one subagent per chapter. Give each subagent its template, `references/style.md`, the sources its chapter maps to in `references/sources.md`, its manifest entries and the existing open items. Have each mark new open items with temporary IDs (`<!-- open-item: TEMP-04-a -->`) and report them. Then merge the items that several chapters report, number them `OI-NNN` after the existing items, replace the temporary markers, and check that no `TEMP-` marker remains.
4. **Check the index** `docs/user-manual/README.md`: a one-paragraph introduction, then `## Contents` with one numbered item per chapter, in order, each linking to its file (`1. [Introduction](01-introduction.md)`), then `## About this folder`. Its chapter titles must match the chapters' level 1 headings. Write it if it is missing, and keep its other sections.
5. **Write `docs/user-manual/open-items.md`** and **`docs/user-manual/manual-state.json`**:

   ```json
   { "sourceCommit": "<full commit ID from step 1>", "checked": "YYYY-MM-DD" }
   ```

6. **Check the manual** (see "Checks").
7. **Build the PDF** with `npm run docs:pdf`.
8. **Run the privacy check** and **report** (see below).

## Refresh

Refresh changes only what drifted. On an unchanged code base it makes no text changes.

1. **Find the baseline.** Read `sourceCommit` from `docs/user-manual/manual-state.json`. If `git merge-base --is-ancestor <sourceCommit> HEAD` fails (for example, after a squash merge), use the last commit that changed the state file: `git log -1 --format=%H -- docs/user-manual/manual-state.json`. If there is no state file, every chapter is affected; tell the user.
2. **List the changed sources**: `git diff --name-only <baseline> HEAD`, plus the paths `git status --porcelain` shows. Match them against the paths in `references/sources.md`; a folder entry covers every file in it, including new files, and an entry given as a file name alone matches that file in any folder. The **Chapters** column gives the chapters each source affects. A change to `docs/domain/glossary.md` also affects chapter 09 and the terms used in every chapter.

   From the repository root, `node .claude/skills/vdyp-user-manual/scripts/changed-sources.mjs` does steps 1 and 2: it prints the baseline, each changed path that matches a source, the affected chapters, whether a "PDF" source changed, whether a capture is needed (for step 3), and the open items whose evidence names a changed file (for step 5). Pass a commit to use another baseline. A matched file that users cannot see, such as a Cypress test (`*.cy.ts`) or an `Admin*` component, still appears; step 4 decides that it changes nothing.
3. **Capture the screenshots** only when `changed-sources.mjs` reports "Capture: needed", or an open `Review` item names stale images that have since been rebuilt, or the user asks for a capture. Otherwise skip this step: no changed path can change a screenshot, and every image stays as committed. To capture, complete "Before capturing", then run the command the script prints: `npm run docs:screenshots` for every workflow, or `node scripts/user-manual/screenshots.mjs --workflow <name>` when only workflow scripts changed. When it names a source of a stack image, check that the image was rebuilt after that change (`npm run docs:doctor`). Note the images the capture reports as new, changed or not captured. The chapter that shows a changed image is affected, even if none of its sources changed.
4. **Update each affected chapter.** For each changed source, read its diff since the baseline (`git diff <baseline> HEAD -- <path>`, and `git diff -- <path>` for uncommitted changes). For each change a user can see (a label, message, limit, default, option, rule, output or file), search the affected chapters for the statements, table rows and captions it touches, and compare them with the current code. Read the whole source again only when the diff does not show enough context. For a changed image, compare it with the committed version (`git show HEAD:docs/user-manual/images/<name>.png`) and check the text around it, including values the text quotes from the image. Edit only the statements that no longer match: do not reword, reorder or reformat text that is still correct. Leave chapters that are not affected unchanged.
5. **Re-check the open items** whose evidence files changed (the script in step 2 lists them). For each, check whether the diff touches what the item describes. Resolve those the code now settles, and update the chapter where the resolution changes what it says.
6. **Update `manual-state.json`** to the current `HEAD` when any source path changed since the baseline, or when step 3 captured the screenshots, even if no chapter or image needed an edit. Otherwise leave it unchanged. This keeps a change that step 3 has captured from calling for a capture again on the next refresh.
7. **Check the manual** (see "Checks"). If any chapter, image or the index changed, or a source marked "PDF" in `references/sources.md` changed, **build the PDF**. Otherwise do not build it: the PDF records the build date and commit, so a rebuild always changes the file.
8. **Run the privacy check** and **report**.

## PDF

1. Run `npm run docs:pdf`. It fails, and writes no PDF, when the README order and the chapter files differ, a link or image is broken, a chapter has more than one level 1 heading, an image or BC Sans did not load, or the text or file shows a local path, the account name or a `file:` link.
2. Fix the cause in the chapters, the index or the images. Do not change the build script to make a check pass.

## When a screenshot is not captured

The capture keeps going when a workflow fails, publishes the screenshots it did capture, and lists each failed workflow under "Not captured", with the error and the screenshots it did not capture. Their images were not updated.

1. **Environment problems.** If the error points to the environment (the session expired, the stack is not running, the samples are not ready, or a time-out while the stack was busy), fix it as described in "Before capturing", and capture that workflow again.
2. **The screen changed, but still exists.** If the documented screen or element is still in the application and only its structure or a selector changed, update the workflow script or the manifest `target`, capture again, and tell the user what you changed.
3. **The screen or element no longer exists.** Do not keep the stale image in the manual:
   - In the chapter, remove the image reference and leave `<!-- review: screenshot <name> was not captured. See OI-NNN. -->` in its place.
   - Add an open item of kind `Review` that names the screenshot and quotes the capture error.
   - Name the section in the report as flagged for review.
   - Leave the manifest entry, the workflow step and the old image file in place until the user decides how to replace them.

## Checks

Run these after generate or refresh, and fix what they find. From the repository root, `node .claude/skills/vdyp-user-manual/scripts/check-manual.mjs docs/user-manual` runs every check in this list except the first and the glossary comparison, and prints each hit. It cannot judge context: a hit such as "administrator" in the explanation of a cancelled projection is allowed.

- `npm run docs:screenshots:check` passes.
- Each chapter has exactly one level 1 heading, and the index lists every chapter in file name order.
- Every link between chapters points to an existing file and heading.
- Search the chapters for:
  - `VDYP7` and `VDYP 7`. These may appear only inside the code-formatted file and column names that the application requires (for example `VDYP7_INPUT_POLY.csv`).
  - `admin`, `Admin` and `dashboard`. "Administrator" may appear only where a chapter explains a projection cancelled by an administrator.
  - Batch internals: `chunk`, `partition`, `thread`, `NATS`, `replica`, `queue size`.
  - Terms that differ from `docs/domain/glossary.md`, and the plain-language rules in `references/style.md`.
- Every image a chapter shows has the manifest `description` as its alternative text.

## Privacy check

Run it whenever images or the PDF changed, before reporting:

1. View every new or changed image. The only person's name allowed is "Sample User". Stop and report if any image shows a real name, an email address, a Business BCeID identifier, a projection that is not a sample, or any other personal information. Do not commit such an image; add a mask to its manifest entry, or fix the workflow, and capture again.
2. `git status --porcelain` must not list `frontend/scripts/user-manual/.auth/` or `frontend/scripts/user-manual/.captures/`.
3. Search the changed text files for credentials and tokens, for example `USER_MANUAL_BCEID_PASSWORD=`, `password`, `Bearer ` and `eyJ`. Report any real hit.

## Report

End with a short report to the user:

- the operation, and the baseline and commit for refresh;
- the chapters and sections changed, or "no text changes";
- the images that are new, changed or not captured, and the sections flagged for review;
- the open items added and resolved;
- whether the PDF was rebuilt;
- the checks run and their results, and anything not checked.

Nothing is committed unless the user asks.
