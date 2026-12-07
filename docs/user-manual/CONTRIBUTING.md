# Contributing to the user manual

This guide is for developers and maintainers who update the VDYP user manual. The manual itself is described in [README.md](README.md). The full procedure that Claude follows, including the rules for writing chapters, is the `vdyp-user-manual` skill in `.claude/skills/vdyp-user-manual/SKILL.md`.

## What is made by hand

| Part | Made by | Edit by hand? |
| --- | --- | --- |
| Chapters (`NN-name.md`) and `README.md` | The skill, or a person | Yes |
| Screenshot manifest (`screenshots.json`) | The skill, or a person | Yes |
| Open items (`open-items.md`) | The skill, and the reviewers who resolve them | Yes |
| Screenshots (`images/`) | `npm run docs:screenshots` | No |
| PDF (`vdyp-user-manual.pdf`) | `npm run docs:pdf` | No |
| `manual-state.json` | The skill | No |

The scripts are in `frontend/scripts/user-manual/` and `frontend/scripts/build-manual-pdf.mjs`. The decision to build the PDF with marked and Playwright is recorded in [ADR-0001](../adr/0001-build-the-user-manual-pdf-with-marked-and-playwright-core.md).

## One-time setup

You need Node.js at the version the frontend uses, Docker, and a Business BCeID account that can sign in to the local stack. Run these once in `frontend/`:

```
npm ci
npx playwright-core install chromium
```

Run the second command again after `playwright-core` is upgraded.

## Update the manual with Claude

In Claude Code, run `/vdyp-user-manual` with one of these operations:

| Operation | Use it when |
| --- | --- |
| `refresh` | The application changed. This is the default. |
| `generate` | You want the whole manual written again from nothing. It asks before it replaces the chapters. |
| `pdf` | You only want the PDF built again. |

Claude starts the stack, the sign-in, the seeding and the capture itself. When you need to sign in, it tells you to do so in the browser window that opens. It also stops and asks when the capture finds projections that are not samples, because they are yours. It does not commit: review its changes and commit them yourself.

## Capture the screenshots yourself

1. From the repository root, build and start the stack:

   ```
   docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.user-manual.yml up -d --build
   ```

   Docker rebuilds only the images whose sources changed, so this takes about 25 seconds when nothing changed. Run it every time, so that the screenshots show your latest changes. `docker-compose.user-manual.yml` builds the backend and the batch service as JVM images, which build in about a minute and a half instead of the ten minutes the production native images take. The native images are kept: start the stack without that file to go back to them.

2. In `frontend/`, sign in, seed the sample projections and capture:

   ```
   npm run docs:login
   npm run docs:seed
   npm run docs:screenshots
   ```

   `docs:login` reuses the saved session while it is valid. Otherwise it opens a browser window, where you sign in with Business BCeID within five minutes. `docs:seed` deletes your projections whose title matches a sample title, and creates the samples again (about a minute and a half). `docs:screenshots` captures every workflow (about five minutes), copies only the images that changed to `images/`, and checks that the manifest, the images and the chapters agree.

Other commands, run in `frontend/`:

| Command | What it does |
| --- | --- |
| `node scripts/user-manual/screenshots.mjs --workflow <name>` | Captures one workflow, for example after it failed. Repeat `--workflow` for more. |
| `npm run docs:screenshots:check` | Only checks that the manifest, the images and the chapters agree. |
| `node scripts/user-manual/seed.mjs --clean` | Only deletes the sample projections. |
| `node scripts/user-manual/login.mjs --fresh` | Signs in again even when the saved session is valid. |
| `npm run docs:pdf` | Builds the PDF. |

Windows PowerShell drops the `--` in `npm run <script> -- --option`, so call `node` directly when a script needs options.

To add or change a screenshot, change its entry in `screenshots.json` and its step in the workflow script in `frontend/scripts/user-manual/workflows/`, then capture that workflow. Never edit an image by hand: the next capture overwrites it.

The screenshots do not change from run to run. The capture fixes the time zone, the window size, the user name ("Sample User"), and the times and statuses the projections show (`freeze.mjs`). It ignores the small differences Chromium draws at the edges of icons and fields (`publish.mjs`). Do not loosen those limits to hide a real change.

## Credentials

- Type your credentials only in the browser window that `docs:login` opens. The scripts never read or type them. Do not give them to Claude.
- The session is saved in `frontend/scripts/user-manual/.auth/`, which git ignores. The sign-in refuses to save a session that git does not ignore. Never commit it.

## Before you commit

1. Look at every new or changed image. The only name allowed is "Sample User". Do not commit an image that shows a real name, an email address, a Business BCeID identifier or a projection that is not a sample.
2. `npm run docs:screenshots:check` passes.
3. If a chapter, an image or the index changed, build the PDF with `npm run docs:pdf`. Otherwise do not: every build changes the file, because it records the build date and commit.
4. `git status` does not list `frontend/scripts/user-manual/.auth/` or `frontend/scripts/user-manual/.captures/`.
5. If you run Prettier on scripts outside `frontend/`, pass `--config frontend/.prettierrc.yml`.

When you edit a chapter by hand, follow the rules in the skill and its style guide (`references/style.md`). To resolve an open item, set its Status to `Resolved YYYY-MM-DD: <how>`, and remove its `<!-- open-item: OI-NNN -->` comment from the chapter. Never delete a row or reuse an ID.

## Settings

| Environment variable | Use |
| --- | --- |
| `USER_MANUAL_HEADED` | Set to `1` to watch the browser during the seeding and the capture. `docs:login` always shows its browser. |
| `USER_MANUAL_BASE_URL` | The address of the local UI. The default is `http://localhost:5173/`. Only local addresses are accepted. |

## Troubleshooting

| Message or problem | Fix |
| --- | --- |
| "The local stack is not running" | Build and start the stack (step 1). |
| "The UI container needs ..." | Build and start the stack (step 1). |
| "The saved sign-in session has expired or is missing" | Run `npm run docs:login`. |
| "The sample projections are not ready" | Run `npm run docs:seed`. |
| "Deleting a projection failed with HTTP 500" | A service the backend needs, such as COMS, is not running. Build and start the stack (step 1). |
| A workflow is listed under "Not captured" | If the error names a problem above, fix it and capture that workflow again. Otherwise the screen changed: update the workflow script or the manifest `target`. |
| Chromium is not found | Run `npx playwright-core install chromium` in `frontend/`. |
| An option such as `--workflow` is ignored | Windows PowerShell dropped the `--`. Call `node scripts/user-manual/<script>.mjs` directly. |
