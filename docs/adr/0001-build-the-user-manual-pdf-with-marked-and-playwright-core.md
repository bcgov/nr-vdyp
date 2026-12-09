# ADR-0001: Build the user manual PDF with marked and playwright-core

- Status: Accepted
- Date: 2026-12-02
- Deciders: Peter Minter
- Related: VDYP-1511, bcgov/nr-hbs#27

## Context

VDYP-1511 adds a user manual for standard users of the VDYP web application. The manual is kept as Markdown chapters in `docs/user-manual/`, and it must also be published as a PDF with:

- a title page that shows the application version and the generation date;
- a table of contents;
- page numbers;
- the embedded screenshots, at a readable size;
- links between chapters that work inside the PDF;
- a print stylesheet that sets Letter page size, margins, headings, tables and code blocks, using BC Gov documentation styling.

The ticket proposes converting the Markdown to HTML and rendering it with headless Chromium, so that no LaTeX or Pandoc installation is needed, and leaves the final tool choice to the developer.

The frontend has no dependency that can produce a PDF today. `frontend/package.json` uses Cypress 15.21.1 for tests, and Cypress cannot write a page to PDF. The frontend has no Playwright, Puppeteer or Markdown library.

bcgov/nr-hbs#27 (merged 2026-11-12) builds the Harvest Billing System user manual PDF with `marked` and Playwright Chromium in `frontend/scripts/build-manual-pdf.mjs`. Reusing that design reduces the work and keeps BC Gov projects consistent.

The PDF is committed to the repository, so the build must be repeatable from the committed Markdown with no manual steps, and its output must not carry local file paths or user names.

## Decision

1. Add `marked` and `playwright-core` to the `devDependencies` of `frontend/package.json`, with exact versions. Do not add `playwright` or `@playwright/test`.
2. Add `frontend/scripts/build-manual-pdf.mjs`, ported from bcgov/nr-hbs#27, and run it with `npm run docs:pdf` from `frontend/`.
3. The script:
   - reads the chapter files `docs/user-manual/NN-*.md` in file name order, and fails with a clear message if that order differs from the chapter list in `docs/user-manual/README.md`;
   - renders each chapter with `marked` in GitHub-flavoured Markdown mode;
   - prefixes every heading ID with its chapter ID, rewrites links between chapters as anchors in the document, and renders links to files outside the manual as plain text;
   - renders each image as a figure whose caption is the image's alt text;
   - builds one HTML document with a title page, a table of contents, and the chapters, each chapter starting on a new page. The title page shows the application name, the application version from `frontend/package.json`, the short git commit ID and the generation date. The table of contents links to each chapter and shows no page numbers;
   - prints the document with the Chromium `page.pdf()` call: Letter format, backgrounds printed, the stylesheet's page size preferred, and a footer that shows the page number and the total number of pages;
   - writes `docs/user-manual/vdyp-user-manual.pdf`.
4. The print stylesheet uses BC Sans from `@bcgov/bc-sans` and colours from `@bcgov/design-tokens`, which the frontend already depends on. Figures and table rows never split across pages. A table may continue onto the next page between rows, and its header row repeats there. A heading never stands alone at the foot of a page.
5. Each developer installs the Chromium build once with `npx playwright-core install chromium`.

## Alternatives considered

- **Pandoc with a LaTeX engine.** Rejected because every developer machine would need Pandoc and a LaTeX distribution installed, which the ticket asks to avoid.
- **Puppeteer.** Rejected in favour of `playwright-core` because the nr-hbs script uses the Playwright API and ports with almost no changes. Puppeteer would also have met the requirements.
- **`playwright` or `@playwright/test`.** Rejected because the build needs only browser automation, not a second test runner. Cypress stays the test framework for the frontend.
- **Cypress.** Rejected because Cypress cannot write a page to PDF.
- **Paged.js, to show page numbers in the table of contents.** Rejected because the acceptance criteria require a table of contents and page numbers, but not page numbers within the table of contents. The Chromium footer supplies the page numbers, and Paged.js would add a dependency and a separate rendering pass.

## Consequences

- One command builds the PDF from the committed Markdown. It needs Node.js and the downloaded Chromium, but no system packages.
- The build follows the same design as nr-hbs, so fixes and improvements can move between the two projects.
- The frontend gains two development dependencies to keep current. The Chromium build depends on the `playwright-core` version, so an upgrade can change the PDF layout slightly, and the PDF should be checked after each upgrade.
- Each developer must download Chromium once before the first build.
- The table of contents has no page numbers. Readers follow its links or use the page footer.
- Long tables, such as the parameter table, can continue across pages between rows. This replaces the ticket's original rule that no table splits across pages.
- Every build embeds the generation date, the commit ID and a creation timestamp, so the PDF file changes on every build. To avoid needless binary changes in the repository, the user manual skill rebuilds the PDF only when a chapter or an image has changed. The commit ID on the title page is the commit before the one that contains the PDF.
- Images are loaded through `file://` URLs. Before each commit, the PDF must be checked for local file paths and user names.
- The PDF build does not run in CI. That is outside the scope of VDYP-1511.
