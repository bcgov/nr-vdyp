# Sources of truth for the VDYP user manual

Inventory taken at commit `a25fb063f` on 2026-12-02. The **Chapters** column was added on 2026-12-03.

This file lists every source the `vdyp-user-manual` skill reads, the order in which it reads them, which source wins when two disagree, and the chapters each source affects. The skill reads the code itself on every run; this file records where to look, not the values found there.

Refresh uses the **Chapters** column: when a listed path changes, the chapters it names are affected. A folder entry covers every file in the folder, including new files, and an entry given as a file name alone matches that file in any folder. `scripts/changed-sources.mjs` applies these rules. "PDF" means the PDF title page; "All" means the terms used in every chapter.

## Rules that apply to every source

- Read only the VDYP8 code base and the documentation in this repository. Do not use, cite or link to VDYP7 documentation.
- Describe only standard web application users. Skip `frontend/src/views/AdminDashboardView.vue` and every `Admin*` component, except where an administrator action changes what a standard user sees (see "Administrator effects" below).
- Describe behaviour a user can see. Leave out batch service internals: partition or chunk size, thread counts, queueing between replicas, progress push intervals and internal time-outs.
- Where the code does not confirm a behaviour, record it as an open item instead of guessing.

## Order of precedence

When sources disagree, the higher source wins and the difference is recorded as an open item.

1. Frontend code: what the user sees, the labels, defaults and limits the user meets.
2. Backend and library validation code: what the system accepts and rejects.
3. The help service (`GET /api/v8/help`): descriptions only, and only where they agree with 1 and 2.
4. Repository documentation: `docs/domain/glossary.md` for terms, `docs/architecture/overview.md` for system behaviour.

## Read order

### 1. Terms and context

| Source | Used for | Chapters |
|---|---|---|
| `docs/domain/glossary.md` | The terms every chapter must use; the Glossary chapter | 09, All |
| `docs/architecture/overview.md` | Projection lifecycle and system context, confirmed against the code below | 01, 07 |
| `frontend/package.json` (`version`) | The application version on the title page | PDF |

### 2. What a standard user sees (frontend)

| Source | Used for | Chapters |
|---|---|---|
| `frontend/src/router/routes.ts`, `frontend/src/router/router.ts` | Pages a standard user can reach; access handling | 02, 03 |
| `frontend/src/main.ts`, `frontend/src/services/keycloak.ts` | Sign-in and sign-out (describe BC Gov Common Single Sign-on only, not individual identity providers) | 02 |
| `frontend/src/components/layout/` (`TheHeader.vue`, `UserMenu.vue`, `TheFooter.vue`, `HeaderTitle.vue`, `TrainingSupport.vue`), `frontend/src/layouts/DefaultLayout.vue` | Page frame, user menu, version line, training and support | 02, 08 |
| `frontend/src/views/ProjectionListView.vue`, `frontend/src/components/projection/list/` (non-`Admin*` files) | Projection list: table and card views, sorting, pagination, actions menu, bulk actions, dialogs, status display | 03, 07 |
| `frontend/src/views/ProjectionDetail.vue` | Create, edit and view a projection; header buttons; tabs | 03, 06, 07 |
| `frontend/src/components/projection/input/` (all subfolders, non-`Admin*` files) | Input sections in order, field labels, controls, defaults, Run and Cancel | 04, 05, 07 |
| `frontend/src/components/projection/reporting/` | Yield Table, Progress Log, Alert Log and Debug Log tabs; Print and Download | 06 |
| `frontend/src/components/common/` (dialogs, notifications) | Confirmation dialogs and notices | 03, 08 |
| `frontend/src/constants/constants.ts`, `message.ts`, `options.ts`, `defaults.ts`, `csvHeaders.ts` | Exact labels, messages, option lists, defaults, limits and expected CSV headers | 03, 04, 05, 06, 07, 08 |
| `frontend/src/validation/` | On-screen validation rules and messages | 04, 05, 08 |
| `frontend/src/services/projection/modelParameterService.ts`, `fileUploadService.ts` | Which parameters each input mode sends, and which are fixed | 04, 05 |
| `frontend/src/services/projectionService.ts`, `frontend/src/utils/util.ts` | Status mapping and labels, which actions are allowed, date formats | 03, 07 |
| `frontend/src/plugins/vuetify.ts`, `frontend/Caddyfile` | Theme; runtime flags such as `VITE_SITE_INDICES_TABLE_ENABLED` (the manual documents the Site Indices table layout) | 04 |

### 3. What the system accepts (backend and library)

| Source | Used for | Chapters |
|---|---|---|
| `backend/src/main/java/ca/bc/gov/nrs/vdyp/backend/services/upload/CsvUploadValidator.java`, `CsvUploadSchemas.java` | File name, type, size and header rules for uploads | 04, 08 |
| `backend/src/main/resources/application.properties` | User-visible limits: upload size, Debug Mode polygon limit, projection expiry, Stuck time-out. Check the deployment for overrides (see "Values confirmed outside the code"). | 03, 04, 06, 07 |
| `lib/vdyp-extended-core/src/main/java/ca/bc/gov/nrs/vdyp/ecore/projection/input/HcsvPolygonRecordBean.java` | Polygon file columns and validation | 04 |
| `lib/vdyp-extended-core/src/main/java/ca/bc/gov/nrs/vdyp/ecore/projection/input/HcsvLayerRecordBean.java` | Layer file columns, species entries (including `NA` and 0% entries, VDYP-1473) and validation | 04 |
| `lib/vdyp-extended-core/src/main/java/ca/bc/gov/nrs/vdyp/ecore/projection/input/HcsvPolygonStream.java`, `BeanValidatorHelper.java` | Links between the two files; cross-file rules | 04 |
| `lib/vdyp-extended-core/src/main/java/ca/bc/gov/nrs/vdyp/ecore/model/v1/ValidationMessageKind.java`, `PolygonMessageKind.java` | Alert Log message texts and severities | 04, 06, 08 |
| `lib/vdyp-extended-core/src/main/java/ca/bc/gov/nrs/vdyp/ecore/projection/ProjectionRequestParametersValidator.java`, `ValidatedParameters.java` | Parameter ranges, defaults and cross-field rules | 05 |
| `lib/vdyp-extended-core/src/main/java/ca/bc/gov/nrs/vdyp/ecore/model/v1/Parameters.java`, `UtilizationClassSet.java` | Accepted parameter and option values | 05 |
| `lib/vdyp-si32/src/main/java/ca/bc/gov/nrs/vdyp/si32/vdyp/SpeciesTable.java` | Valid species codes | 04 |

### 4. Descriptions (help service)

| Source | Used for | Chapters |
|---|---|---|
| `backend/src/main/java/ca/bc/gov/nrs/vdyp/backend/services/HelpService.java`, or `curl -s http://localhost:8080/api/v8/help` on the local stack | Parameter descriptions, used only where they agree with sections 2 and 3 | 05 |

### 5. Statuses, outputs and retention

| Source | Used for | Chapters |
|---|---|---|
| `backend/src/main/java/ca/bc/gov/nrs/vdyp/backend/services/ProjectionService.java` | Status transitions and which actions each status allows; Duplicate behaviour | 03, 07 |
| `backend/src/main/java/ca/bc/gov/nrs/vdyp/backend/data/models/ProjectionStatusCodeModel.java`, `db/liquibase/scripts/**/dml/app-vdyp.projection_status_code.sql`, `db/liquibase/scripts/**/dml/app-vdyp.batch_failure_type_code.sql` | Status codes and failure types | 07, 08 |
| `batch/src/main/java/ca/bc/gov/nrs/vdyp/batch/service/BatchResultAggregationService.java` | Files in the result ZIP and the Progress Log summary lines (not batch internals) | 06 |
| `lib/vdyp-extended-core/src/main/java/ca/bc/gov/nrs/vdyp/ecore/projection/output/yieldtable/CSVYieldTableRowValuesBean.java`, `FullReportYieldTableWriter.java`, `YieldTableWriter.java` | Yield table columns and when each is included | 06 |

### 6. Sample data for screenshots

| Source | Used for | Chapters |
|---|---|---|
| `lib/vdyp-integration-tests/src/test/resources/ca/bc/gov/nrs/vdyp/integration_tests/<case>/input/VDYP7_INPUT_POLY.csv` and `VDYP7_INPUT_LAYER.csv` | Seed projections: `full-run-back` (1 polygon, allows Debug Mode), `basic-noback` (9 polygons) and `vdyp-1376` (a layer whose species total 140%, the validation example) | Screenshots only |

## Values confirmed outside the code

The deployment can override configuration values (`charts/app/values-*.yaml`, `.deployer.yml`), so the code alone does not prove a production value. These values were confirmed by the product owner:

| Value | Production value | Confirmed |
|---|---|---|
| Projection expiry (`vdyp.projection.expiry.days`) | 30 days after the last update | 2026-12-02 |

Record any other configuration value the manual states as an open item until someone confirms its production value.

## Administrator effects a standard user sees

Document these, but not the administrator features behind them. Sources: `ProjectionRunProgressBar.vue`, `AdminCancellationBanner.vue`, `ProjectionDetail.vue` (chapters 07 and 08).

- A projection cancelled by an administrator shows the status label "Cancelled", the progress bar text "Projection Cancelled by Administrator" and, when a reason exists, a "Cancel Reason" banner.
- Such a projection can be edited and run again.

## Known conflicts and open items at this commit

These come from the inventory. When generate creates `docs/user-manual/open-items.md`, it adds those that still apply; refresh re-checks them through the open items file.

### Help service against the code

- `HelpService.java` registers the age-rows option as `backGrowEnabled` and the year-rows option as `doIncludeAgeRowsInYieldTable`; swaps the progress and debug logging descriptions; spells `MoF` where the code accepts `MOF`; states wrong defaults for `ageIncrement` and `utils`; and lists wrong values for `progressFrequency`, `utils` and `outputFormat`. A separate fix is proposed.
- The frontend never calls the help service. Many help entries are fixed in code and cannot be set by a user. The user interface sets parameters the help omits (Computed MAI, Culmination Values, report title).

### Frontend limits against backend limits (the manual states the frontend limits)

- Finishing Age: frontend 1 to 1200, backend 1 to 2000.
- Include Specific Year: frontend 1400 to 2500, backend no range.

### Inputs

- `EST_AGE_SPP1` and `EST_HEIGHT_SPP1` do not accept `NA`, while every other optional numeric column does.
- The frontend accepts a file without a header row, but the backend rejects it, and the user sees only "Failed to upload the file. Please try again."
- `LAYER_LEVEL_CODE` is truncated to one character, so layer IDs such as `10` and `11` would collide.
- Some message templates receive the wrong arguments (`PERCENTAGES_INCREASING`, `MISSING_LAYER_CODE`), and the species percent range label reads "Species Code".
- Non-numeric text in some range-checked fields, and an invalid `VDYP7_LAYER_CD`, may raise an unhandled exception; the user-visible result is unconfirmed.

### Outputs and statuses

- The Alert Log is still saved as `ErrorLog.txt`. The manual uses the term "Alert Log" and names the file once.
- "Projection Completed Successfully with Errors" may appear after every Manual Input run, because the Alert Log always contains an information line about BA/TPH substitution. Unconfirmed in the running application.
- Download is offered for Failed projections, but a failed run does not save a result ZIP.
- No source states expected run times.
- Many interface terms are not in the glossary, for example Alert Log, Method, Expiration, Projection Type, Percent Stockable Area and Minimum DBH.

### Found while capturing screenshots

- The Queued screenshot shows 0 of 0 polygons, because the capture freezes the status of a real projection. Check whether a queued projection shows its polygon count.
- The cancellation reason in the administrator-cancelled screenshot is a sample text written by the capture, not a reason the application supplies.
- The Alert Count includes information messages, not only warnings and errors.
