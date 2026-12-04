# Contributing to the user manual

This guide explains how to update the VDYP user manual: how to set up the tools, sign in, capture the screenshots, update the chapters and build the PDF. It is for developers and maintainers. The manual itself is described in [README.md](README.md).

## How the manual is made

| Part | Made by | Edit by hand? |
| --- | --- | --- |
| Chapters (`NN-name.md`) | The `vdyp-user-manual` Claude skill, or a person | Yes, following the rules in "Editing the chapters" |
| Screenshots (`images/`) | `npm run docs:screenshots`, from the local Docker stack | No |
| Screenshot manifest (`screenshots.json`) | A person or the skill | Yes |
| Open items (`open-items.md`) | The skill, and the reviewers who resolve them | Yes |
| PDF (`vdyp-user-manual.pdf`) | `npm run docs:pdf` | No |
| `manual-state.json` | The skill | No |

The scripts are in `frontend/scripts/user-manual/` (sign-in, preflight, seeding and capture) and `frontend/scripts/build-manual-pdf.mjs` (PDF). The skill is in `.claude/skills/vdyp-user-manual/`. The decision to build the PDF with marked and Playwright is recorded in [ADR-0001](../adr/0001-build-the-user-manual-pdf-with-marked-and-playwright-core.md).

## One-time setup

You need:

- Node.js and npm, at the version the frontend uses (see `frontend/AGENTS.md`).
- Docker, to run the local stack.
- A Business BCeID account that can sign in to the local stack.

Run these once in `frontend/`:

```
npm ci
npx playwright-core install chromium
```

The second command installs the Chromium build that the capture and the PDF build use. Run it again after `playwright-core` is upgraded.

## Check what is ready

Run this in `frontend/` before you seed or capture:

```
npm run docs:doctor
```

It takes a few seconds and changes nothing. It checks, in one run:

- that the `vdyp-ui`, `vdyp-backend` and `vdyp-batch` containers are running, each on its latest image;
- whether each image may be older than its sources: it lists the source files written or deleted since the image was built (the sources of each image are in `frontend/scripts/user-manual/stack.mjs`). A file saved again with the same content also counts, so judge from the files it names;
- that the saved sign-in session is valid;
- that the UI container serves the settings the screenshots need;
- that the sample projections are ready, and that no other projection would appear in the screenshots.

For each problem it prints the fix, such as the rebuild command for the stale images, and it ends with "Ready to seed and capture" when nothing is wrong. Run it first: when the session has expired, you can sign in while a rebuild runs.

## Run the local stack

Run these commands from the repository root. The screenshots are captured from the local stack only, with the user manual settings in `docker-compose.user-manual.yml`:

```
docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.user-manual.yml up -d
```

Run the same command after Docker or the machine restarts. A restart can leave the `vdyp-backend`, `vdyp-batch` and `vdyp-ui` containers stopped, and the capture then fails with `ERR_CONNECTION_REFUSED`.

The `vdyp-ui`, `vdyp-backend` and `vdyp-batch` images are built from the checked-out working tree. An image built before your latest changes shows the older behaviour in the screenshots. Rebuild the images whose sources changed:

| Service | Sources |
| --- | --- |
| `vdyp-ui` | `frontend/` |
| `vdyp-backend` | `backend/`, `lib/` |
| `vdyp-batch` | `batch/`, `lib/` |

```
docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.user-manual.yml up -d --build --no-deps vdyp-ui vdyp-backend vdyp-batch
```

With `docker-compose.user-manual.yml`, `vdyp-backend` and `vdyp-batch` are built as JVM images from `user-manual.Dockerfile`, not as the GraalVM native images that `backend/Dockerfile` and `batch/Dockerfile` build for production. A native build takes about ten minutes; a JVM build of both takes about a minute and a half. The JVM images have their own names (`nr-vdyp-user-manual-backend` and `nr-vdyp-user-manual-batch`), so the native images of the usual stack are kept: to go back to them, start the stack without `docker-compose.user-manual.yml`. The first start with the file builds the JVM images.

After rebuilding `vdyp-backend` or `vdyp-batch`, run `npm run docs:seed` (see "Sample projections") so that the current code runs the sample projections again.

## Sign in

The capture and seeding scripts use a saved browser session. To create it, run this in `frontend/`, in your own terminal:

```
npm run docs:login
```

It reuses the saved session while it is still valid. Otherwise it asks for your Business BCeID user name and password; the password is not shown as you type. To sign in again even when the session is still valid, run `node scripts/user-manual/login.mjs --fresh`.

When the session expires, the capture and the seeding stop with "The saved sign-in session has expired or is missing". Run `npm run docs:login` again, then repeat the command that failed.

Keep your credentials to yourself:

- Type them only at the `docs:login` prompts. Do not give them to Claude, and do not let Claude run `docs:login`.
- The session is saved in `frontend/scripts/user-manual/.auth/`, which git ignores. Never commit it. The sign-in refuses to save a session that git does not ignore.
- Instead of the prompts, you may set `USER_MANUAL_BCEID_USERNAME` and `USER_MANUAL_BCEID_PASSWORD` in your terminal. Do not put them in a file in the repository.

## Update the manual with Claude

In Claude Code, run `/vdyp-user-manual` with one of these operations:

| Operation | Use it when |
| --- | --- |
| `refresh` | The application changed. It finds the sources that changed since the commit in `manual-state.json`, captures the screenshots again only when a changed path can change one, updates only the sections and images that no longer match, and builds the PDF if anything changed. |
| `generate` | You want the whole manual written again from nothing. It asks before it replaces the chapters. |
| `pdf` | You only want the PDF built again. |

With no operation, the skill runs `refresh`. When the skill needs you, it stops and asks; for example, when the session has expired, or when the capture finds projections that are not samples. The skill does not commit; review its changes and commit them yourself.

## Editing the chapters

You may edit a chapter by hand. Follow the same rules as the skill:

- Write for standard users of the web application, not for developers or administrators.
- Describe only behaviour that the code confirms. Record anything else in `open-items.md` instead of guessing.
- Follow the style guide in `.claude/skills/vdyp-user-manual/references/style.md`, and use the terms in `docs/domain/glossary.md`.
- Show only screenshots listed in `screenshots.json`, with the manifest `description` as the alternative text. The PDF shows it as the caption.
- Keep the chapter list in `README.md` in step with the chapter files and their level 1 headings.

## Screenshots

Run these in `frontend/`:

| Command | What it does |
| --- | --- |
| `npm run docs:screenshots` | Captures every workflow, copies the images to `images/`, reports the images that are new, changed or unchanged, and checks that the manifest, images and chapters agree. It takes several minutes. |
| `node scripts/user-manual/screenshots.mjs --workflow <name>` | Captures one workflow. Repeat `--workflow` for more. `<name>` is a file name in `frontend/scripts/user-manual/workflows/`, without `.mjs`. |
| `npm run docs:screenshots:check` | Only checks that the manifest, images and chapters agree. |
| `npm run docs:doctor` | Checks the stack, the images, the session, the UI settings and the samples before a capture (see "Check what is ready"). |

Windows PowerShell drops the `--` in `npm run <script> -- --option`, so call `node` directly when a script needs options, as in the table.

To add or change a screenshot:

1. Add or change its entry in `screenshots.json` (the schema is `screenshots.schema.json`). The entry names the workflow script that captures it and the chapter that shows it.
2. Add or change the capture step in the workflow script in `frontend/scripts/user-manual/workflows/`.
3. Capture that workflow and check the image.

Never edit, crop or replace an image by hand: the next capture overwrites it.

### When a capture is needed

A capture is needed only when a change can alter a screenshot. From the repository root, `node .claude/skills/vdyp-user-manual/scripts/changed-sources.mjs` reports "Capture: needed" or "Capture: not needed" for the changes since the commit in `manual-state.json`, and names the paths that call for it:

- a source of the `vdyp-ui`, `vdyp-backend` or `vdyp-batch` image (rebuild the image before you capture);
- a capture script in `frontend/scripts/user-manual/`, other than the scripts that only sign in or check;
- a sample input file, `screenshots.json` or a Compose file.

When only workflow scripts changed, it prints the `--workflow` options that capture those workflows alone. Tests, documentation (including the chapters and the glossary) and the PDF build never call for a capture.

### Unchanged screens

Chromium can draw the edges of icons and field outlines slightly differently from one run to the next. The capture treats an image as unchanged, and does not copy it, when every pixel differs by at most 2 colour levels, apart from a few edge pixels (at most the area of 100 screen pixels) that differ by at most 32 levels. Any larger difference, such as different text, a value, a colour or a layout, counts as a change. The limits are in `frontend/scripts/user-manual/publish.mjs`. Do not raise them to hide a real change.

### Fixed values

The screenshots must not change from run to run. The capture fixes:

- the browser time zone (`America/Vancouver`), the window size (1366 by 900) and the image scale (1.5);
- the user name in the page header, shown as "Sample User";
- the dates, times, run times and statuses that the projections show (see `frontend/scripts/user-manual/freeze.mjs`).

### Privacy

Before you commit new or changed images, look at each one. The only person's name allowed is "Sample User". Do not commit an image that shows a real name, an email address, a Business BCeID identifier, or a projection that is not a sample. Fix the workflow or add a mask to the manifest entry, and capture again.

## Sample projections

The screenshots show sample projections that the seeding creates in your account. Run this in `frontend/`:

```
npm run docs:seed
```

It deletes the sample projections, then creates them again through the application. The samples that run are started one after another and run at the same time; the seeding waits for them all at the end. It deletes only your projections whose title matches a sample title exactly. To keep the samples that are ready and create only the others, run `node scripts/user-manual/seed.mjs --missing`. After rebuilding `vdyp-backend` or `vdyp-batch`, run `npm run docs:seed` without it, so that the current code runs every sample. To only delete the samples, run `node scripts/user-manual/seed.mjs --clean`. The capture checks the samples first:

- When it reports "The sample projections are not ready", run `node scripts/user-manual/seed.mjs --missing`, then capture again.
- When it reports projections that are not samples, decide yourself whether to delete them: they are yours. The screenshots of the projection list must show only the samples.

## Build the PDF

Run this in `frontend/`:

```
npm run docs:pdf
```

It writes `vdyp-user-manual.pdf`, which is committed. The build fails, and writes no PDF, when the chapter list in `README.md` and the chapter files differ, a link or image is broken, a chapter has more than one level 1 heading, an image or the BC Sans font did not load, or the output shows a local path, your account name or a `file:` link. Fix the chapters, the index or the images; do not change the build to make a check pass.

The PDF records the build date and commit, so every build changes the file. Build it only when a chapter, an image or the index changed.

## Open items

`open-items.md` lists questions, conflicts and possible defects found while writing the manual. It is not part of the manual or the PDF.

- To resolve an item, set its Status to `Resolved YYYY-MM-DD: <how>`. Never delete a row or reuse an ID.
- In the chapters, an HTML comment such as `<!-- open-item: OI-001 -->` marks the place an item affects. Readers do not see it. Remove the comment when the item is resolved, and update the text if the resolution changes it.
- The skill records each decision in `.claude/skills/vdyp-user-manual/references/sources.md`, so that a later refresh follows it. Ask Claude to apply a decision you have made, or record it there yourself.

## Settings

| Environment variable | Use |
| --- | --- |
| `USER_MANUAL_BCEID_USERNAME`, `USER_MANUAL_BCEID_PASSWORD` | Optional. Sign-in credentials for `docs:login`, in place of the prompts. |
| `USER_MANUAL_HEADED` | Set to `1` to watch the browser during the sign-in, seeding and capture. |
| `USER_MANUAL_BASE_URL` | The address of the local UI. The default is `http://localhost:5173/`. Only local addresses are accepted. |

## Before you commit

1. `npm run docs:screenshots:check` passes.
2. You have looked at every new or changed image (see "Privacy").
3. The PDF is built if a chapter, an image or the index changed.
4. `git status` does not list `frontend/scripts/user-manual/.auth/` or `frontend/scripts/user-manual/.captures/`.
5. If you run the Prettier formatter on scripts outside `frontend/`, pass `--config frontend/.prettierrc.yml`.

## Troubleshooting

| Problem | Cause and fix |
| --- | --- |
| Not sure what is wrong before a capture | Run `npm run docs:doctor` in `frontend/`. It checks everything the capture needs and prints a fix for each problem. |
| "The saved sign-in session has expired or is missing" | Run `npm run docs:login` in `frontend/`. |
| `ERR_CONNECTION_REFUSED` | The local stack is not running. Start it (see "Run the local stack"). |
| "The sample projections are not ready" | Run `node scripts/user-manual/seed.mjs --missing`. |
| An option such as `--workflow` or `--fresh` is ignored | Windows PowerShell dropped the `--`. Call `node scripts/user-manual/<script>.mjs` directly. |
| Chromium is not found | Run `npx playwright-core install chromium` in `frontend/`. |
| The screenshots show old behaviour | The images are older than your changes. Rebuild them (see "Run the local stack"). |
| A workflow is listed under "Not captured" | Its images were not updated. If the error names one of the problems above, fix it and capture that workflow again. Otherwise the screen changed: update the workflow script or the manifest `target`. |
