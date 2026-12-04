# Chapter templates

The manual has nine chapters, in this order. Each template gives the file name, the level 1 heading, the sections (level 2 headings) in order, what each section must cover, the screenshots the chapter shows, and what to leave out.

The templates set the structure only. Take every label, value, default, range, message and status from the sources in `sources.md` on each run, never from this file. A section may be left out when the code shows the application has no such feature; record that as an open item of kind `Review` so a person confirms it.

The **Screenshots** lists name manifest entries in `docs/user-manual/screenshots.json`. Each entry's `chapter` field must name the chapter file listed here.

## Rules for every chapter

- The level 1 heading is the chapter title, exactly as the index lists it.
- Start with one or two sentences that say what the chapter covers and who needs it.
- Put each screenshot directly after the paragraph or step it illustrates, never two screenshots in a row without text between them.
- Link to another chapter where it covers a topic in more detail, rather than repeating it.
- A section may use level 3 headings for its parts, for example one per input panel. Do not go deeper than level 3.

## 01 Introduction

File `01-introduction.md`, heading `# Introduction`.

| Section | Covers |
| --- | --- |
| `## What VDYP is` | What VDYP does, in plain terms, from the glossary entry for VDYP and the system context in `docs/architecture/overview.md`. |
| `## Intended use` | The uses the repository documentation states: yield predictions for unmanaged British Columbia stands, for inventory and timber supply applications. |
| `## Limitations` | Only limitations the repository documents or the code enforces. Anything else is an open item. |
| `## About this manual` | Who the manual is for, that it covers the web application only, and one line per chapter on what it covers. |

Screenshots: none.

Leave out: the history of VDYP, VDYP7, the R package, administrator features, and the system architecture beyond what a user needs.

## 02 Getting started

File `02-getting-started.md`, heading `# Getting started`.

| Section | Covers |
| --- | --- |
| `## What you need` | A web browser, and an IDIR, Business BCeID or BC Services Card account; no access request is needed (see "Decisions from review" in `sources.md`). |
| `## Signing in` | How to open the application and sign in through BC Gov Common Single Sign-on. Do not describe the screens of individual identity providers or sign-in partners. |
| `## The application window` | The header, the user menu, the footer and the training and support information, as `frontend/src/components/layout/` shows them. |
| `## Your first visit` | What the projection list shows before any projection exists, and where to start. |
| `## Signing out` | How to sign out, from the user menu. |

Screenshots: `projection-list-empty`.

Leave out: identity provider screens and internal identifiers, and Keycloak or token details. Name the account types only under `## What you need`.

## 03 Managing projections

File `03-managing-projections.md`, heading `# Managing projections`.

| Section | Covers |
| --- | --- |
| `## The projection list` | The columns, sorting, pagination, and the card view on narrow screens. |
| `## Creating a projection` | The New Projection menu and the two input modes, with a link to chapter 04 for the inputs and chapter 05 for the parameters. |
| `## Actions for each status` | A table with one row per status and one column per action (for example Run, Edit, View, Duplicate, Download, Cancel, Delete), marking which actions each status allows. Take both from `projectionService.ts`, `util.ts` and the actions menu components. |
| `## Viewing and editing a projection` | How to open a projection, and when it opens for editing or read only. |
| `## Duplicating a projection` | What a duplicate copies, its title, and its status. |
| `## Cancelling a projection` | Which statuses allow it and what happens to the projection. |
| `## Deleting a projection` | The confirmation, and that deletion cannot be undone. |
| `## Working with several projections` | Selecting projections and the bulk actions. |
| `## Expiration` | When a projection expires, how the list shows it, and what happens when it expires. Production keeps projections for 30 days after their last update (confirmed by the product owner, see `sources.md`). |

Screenshots: `projection-list`, `new-projection-menu`, `actions-menu-draft`, `actions-menu-ready`, `actions-menu-running`, `duplicate-confirmation`, `cancel-confirmation`, `delete-confirmation`, `bulk-action-bar`, `bulk-delete-confirmation`.

Leave out: administrator actions and other users' projections.

## 04 Projection inputs

File `04-projection-inputs.md`, heading `# Projection inputs`.

| Section | Covers |
| --- | --- |
| `## Input modes` | Manual Input and File Upload: what each is for, and which to choose. |
| `## Manual Input` | One level 3 section per input panel that describes the stand (for example Species Information, Site Information and Stand Information), in the order the application shows them. For each panel, a table of fields: label, what to enter, valid values or range, default. |
| `## File Upload` | The files the user attaches, and the rules each file must meet: name, type, size and header row. |
| `## Polygon file` | A table of columns: column name, required or optional, what it holds, valid values. Take the columns and rules from `HcsvPolygonRecordBean.java` and the validators. |
| `## Layer file` | The same table for the first 38 columns of the layer file, including how species entries of `NA` and 0% are handled. Leave out the optional columns 39 to 51 (see "Decisions from review" in `sources.md`). |
| `## How the two files fit together` | How layer rows link to polygon rows, and the cross-file rules. |
| `## Common validation messages` | A table of the messages users meet most often, on screen and in the Alert Log: the message as shown, what it means, how to fix it. |

Screenshots: `manual-input-add-species`, `manual-input-species`, `manual-input-site`, `manual-input-stand`, `file-upload-files`, `validation-species-total`.

Leave out: parameters (chapter 05), internal class names and code identifiers other than file column names, and fields that the code fixes and the user cannot set.

## 05 Projection parameters

File `05-projection-parameters.md`, heading `# Projection parameters`.

| Section | Covers |
| --- | --- |
| `## About parameters` | What parameters control, and that each input mode offers a different set. |
| One level 2 section per parameter panel (for example `## Report Details`, `## Minimum DBH Limit by Species Group` and `## Report Settings`), in the order the application shows them | A table with one row per parameter a standard user can set: label as shown, description, default, valid values or range, the input modes that offer it. Where the frontend and backend ranges differ, state the frontend range and record an open item of kind `Conflict`. Use help service descriptions only where they agree with the code. |

Screenshots: `manual-input-report-details`, `file-upload-report-details`, `file-upload-minimum-dbh`, `manual-input-report-settings`, `validation-age-range`.

Leave out: parameters the code fixes and the user cannot set, and help service entries that do not match a control in the user interface.

## 06 Projection outputs

File `06-projection-outputs.md`, heading `# Projection outputs`.

| Section | Covers |
| --- | --- |
| `## Viewing results` | What the projection shows after a successful run: status, run time, polygons processed, alert count. |
| `## Yield Table` | The yield table, its columns and when each appears, and how to read a row. |
| `## Progress Log and Alert Log` | What each log records, and how to read an Alert Log message. |
| `## Debug Log` | When it is available (Debug Mode and its polygon limit) and what it records. |
| `## Printing and downloading` | The Print and Download actions, the files a download contains, and the output formats available. |

Screenshots: `file-upload-results`, `file-upload-download-menu`, `manual-input-yield-table`, `manual-input-progress-log`, `manual-input-alert-log`.

Leave out: how the batch service writes or stores results.

## 07 Batch projections

File `07-batch-projections.md`, heading `# Batch projections`.

| Section | Covers |
| --- | --- |
| `## Running a projection` | When Run Projection becomes available, and what happens after the user selects it. |
| `## Projection statuses` | A table of every status a standard user can see: label as shown, what it means, what the user can do next. Include the status of a projection cancelled by an administrator. |
| `## Following a running projection` | The progress display and what each part shows. |
| `## Projections cancelled by an administrator` | What the user sees (the status, the message and, when given, the reason), and that the user can edit the projection and run it again. Do not describe the administrator feature or screens behind it. |
| `## Run times` | Only what the code or repository documentation confirms. If no source states expected run times, say only what the user sees while waiting, and record an open item of kind `Unconfirmed`. |

Screenshots: `manual-input-ready-to-run`, `file-upload-ready-to-run`, `projection-list-statuses`, `run-status-queued`, `run-status-running`, `run-status-failed`, `run-status-cancelled`.

Leave out: batch service internals (see `style.md`).

## 08 Troubleshooting and FAQ

File `08-troubleshooting.md`, heading `# Troubleshooting and FAQ`.

| Section | Covers |
| --- | --- |
| `## Problems and solutions` | One level 3 section per problem a user can meet, named by its symptom (for example "My file upload is rejected", "My projection failed", "My projection is stuck", "My projection was cancelled", "My projection is no longer in the list"). Under each: the message or status the user sees, the cause the code confirms, and what to do. |
| `## Frequently asked questions` | Short questions and answers, each answered from confirmed behaviour and linked to the chapter that covers it. |
| `## Getting help` | The training and support information the application shows. |

Screenshots: none. Link to the screenshots in other chapters instead.

Leave out: causes the code does not confirm, and workarounds that need administrator access.

## 09 Glossary

File `09-glossary.md`, heading `# Glossary`.

| Section | Covers |
| --- | --- |
| (no level 2 sections) | One table, sorted alphabetically: term, definition. |

Include the terms from sections 1 to 4 of `docs/domain/glossary.md` that the manual uses. Rewrite each definition in plain language without changing its meaning, and leave out class names, code identifiers and source notes.

- Leave out the platform terms (section 5), VDYP7, and terms only developers meet.
- For a term the manual uses that the glossary does not define (for example a user interface label such as Alert Log), add a definition confirmed from the code and record an open item of kind `Glossary` so the team can add it to `docs/domain/glossary.md`.
- The glossary marks some definitions `Inferred`. Use them, and record one open item of kind `Glossary` that lists the inferred terms the chapter uses, for subject matter expert review.

Screenshots: none.
