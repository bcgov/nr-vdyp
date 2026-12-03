# Projection outputs

This chapter describes the results of a projection: the yield table, the logs, and the files you can print or download. Read it when a projection has finished and you want to read, keep or share its results.

## Viewing results

A projection has results when its status is **Ready**. To open a projection, see [Viewing and editing a projection](03-managing-projections.md#viewing-and-editing-a-projection). A **Ready** projection opens read only.

The top of the page shows four tiles and a progress bar:

| Tile | What it shows |
| --- | --- |
| **Status** | The projection status. For a finished projection, this is **Ready**. |
| **Time Elapsed** | The time from the start of the run to its end, for example "0m 45s". Longer runs also show hours and days. |
| **Polygons Processed** | The number of polygons processed, out of the total number of polygons, for example "9/9". |
| **Alert Count** | The number of alerts the projection recorded. <!-- open-item: OI-042 --> |

Point to the **Polygons Processed** tile to see the number of "Polygons Successfully Projected" and "Polygons Failed to Project". A polygon fails to project when it has at least one error alert. Point to the **Alert Count** tile to see the number of **Errors**, **Warnings** and **Info Messages**, and the number of polygons each one affects.

Below the tiles, the progress bar reads **Projection Complete** and **Done**. The rest of the page depends on the input mode of the projection.

- **File Upload**: the page shows the parameter panels, read only, and a **Download** button at the top right. The results are not shown on the page. Download them as a ZIP file (see [Printing and downloading](#printing-and-downloading)).
- **Manual Input**: the page shows the tabs **Parameters**, **Yield Table**, **Progress Log** and **Alert Log**, and a **Debug Log** tab when Debug Mode was on. The page opens the **Yield Table** tab, or the **Alert Log** tab if the yield table is empty.

![A completed File Upload projection, with its status, run time, polygons processed and alert count.](images/file-upload-results.png)

The **Parameters** tab shows the inputs and parameters of the projection, read only. The other tabs are available only when the projection is **Ready**.

If the application cannot load the results of a Manual Input projection, it shows "Failed to load projection results. Please try downloading the report instead." Use **Download** to get the results as a ZIP file.

The results stay available until the projection expires. See [Expiration](03-managing-projections.md#expiration).

## Yield Table

The yield table holds the projected values for each polygon and layer, by age. For each row, read across to see the projected stand at that age.

The application produces the yield table as a comma-separated values (CSV) file, `YieldTable.csv`. For a Manual Input projection, the **Yield Table** tab also shows a formatted text version of the same yield table. A File Upload projection has only the CSV file, which you get by downloading the results.

### The Yield Table tab

The **Yield Table** tab of a Manual Input projection shows the report title, then "VDYP Yield Table" and the species composition of the stand. Below them is the table, one row per age, from the starting age to the finishing age in steps of the increment.

![The Yield Table tab of a completed Manual Input projection.](images/manual-input-yield-table.png)

The table has these columns. The settings named in the third column are in the **Report Details** and **Report Settings** panels. See [Report Details](05-projection-parameters.md#report-details) and [Report Settings](05-projection-parameters.md#report-settings).

| Column | What it holds | When it appears |
| --- | --- | --- |
| TOT AGE | Total age of the stand, in years. | Always |
| Site HT (m) | Dominant height, in metres. | Always |
| Scnd HT (m) | Dominant height of the secondary species, in metres. | **Secondary Species Height** is selected |
| Lorey HT (m) | Lorey height, in metres. | Always |
| Quad Stnd DIA (cm) | Quadratic mean diameter, in centimetres. | Always |
| BA (m\*\*2/ha) | Basal area, in square metres per hectare. | Always |
| TPH (trees/ha) | Trees per hectare. | Always |
| Whole Stem VOLUME (m\*\*3/ha) | Whole stem volume, in cubic metres per hectare. | **Projection Type** is **Volume** or **Both** |
| Close Utilization VOLUME (m\*\*3/ha) | Close utilization volume. | **Projection Type** is **Volume**, **CFS Biomass** or **Both** |
| Net Decay VOLUME (m\*\*3/ha) | Volume net of decay. | **Projection Type** is **Volume** or **Both** |
| Net Decay and Waste VOLUME (m\*\*3/ha) | Volume net of decay and waste. | **Projection Type** is **Volume** or **Both** |
| Net Decay Waste, Brkg VOLUME (m\*\*3/ha) | Volume net of decay, waste and breakage. | **Projection Type** is **Volume** or **Both** |
| MAI (m\*\*3/ha) | Mean annual increment (MAI): the volume divided by the age. Each volume then shows as a pair of columns, VOLUME and MAI, under the volume name. | **Computed MAI** is selected |
| Stem, Bark, Branch and Foliage (tons/ha) | Canadian Forest Service (CFS) biomass, in tonnes per hectare, under the heading CFS Biomass. | **Projection Type** is **CFS Biomass** or **Both** |

When **Culmination Values** is selected, a "CULMINATION VALUES" section appears above the table. It gives the culmination value of each volume and the age at which it occurs.

When **By Species** is selected, the tab shows "WARN: By Species values are only visible in the CSV version of the Yield Table". Download the yield table to see the values for each species.

A row can show only the age and the height. This happens at ages younger than the first age with yields. A note below the table gives that age, for example "NOTE: Yields are not predicted prior to age 60".

Below the table, the tab shows:

- **Notes.** Lines that start with "INFO:", "WARN:" or "NOTE:". They repeat the alerts for the polygon and state the values the model assumed, such as a default crown closure or the percent stockable area used.
- **TABLE PROPERTIES.** The settings and stand values used for the run, such as the starting and finishing total age, the age increment, the projected values and the minimum diameter at breast height (DBH) limit for each species group. <!-- open-item: OI-043 -->
- **Species Parameters.** For each species: the percent of the composition, total age, breast height age, height, site index and years to breast height.
- **Site Index Curves Used.** The site curve used for each species and age range.
- **Additional Stand Attributes.** Any other stand attributes applied, or "None Applied."

### The CSV yield table

The CSV file has one row for each polygon, layer and age. Its first row holds the column names. File Upload projections include year rows as well as age rows.

| Column | What it holds | When it appears |
| --- | --- | --- |
| `TABLE_NUM` | The yield table number. Each polygon and layer combination has its own number. | File Upload only |
| `FEATURE_ID`, `DISTRICT`, `MAP_ID` | The polygon identifiers from the polygon file. | File Upload only |
| `POLYGON_ID` | The polygon identifier. | File Upload, when **Polygon ID** is selected |
| `LAYER_ID` | The layer identifier from the layer file. | File Upload only |
| `PROJECTION_YEAR` | The calendar year of the row. | File Upload only |
| `PRJ_TOTAL_AGE` | Total age of the stand. | Always <!-- open-item: OI-044 --> |
| `SPECIES_1_CODE` to `SPECIES_6_CODE`, `SPECIES_1_PCNT` to `SPECIES_6_PCNT` | The code and percent of up to six species in the layer. | Always |
| `PRJ_PCNT_STOCK` | Percent stockable area. | Always |
| `PRJ_SITE_INDEX` | Site index. | Always |
| `PRJ_DOM_HT` | Dominant height. | Always |
| `PRJ_SCND_HT` | Dominant height of the secondary species. | **Secondary Species Height** is selected |
| `PRJ_LOREY_HT` | Lorey height. | Always |
| `PRJ_DIAMETER` | Quadratic mean diameter. | Always |
| `PRJ_TPH` | Trees per hectare. | Always |
| `PRJ_BA` | Basal area. | Always |
| `PRJ_VOL_WS`, `PRJ_VOL_D`, `PRJ_VOL_DW`, `PRJ_VOL_DWB` | Whole stem volume, and volume net of decay; of decay and waste; and of decay, waste and breakage. | **Projection Type** is **Volume** or **Both** |
| `PRJ_VOL_CU` | Close utilization volume. | **Projection Type** is **Volume**, **CFS Biomass** or **Both** |
| `PRJ_SP1_VOL_WS` to `PRJ_SP6_VOL_DWB` | The same five volumes for each of up to six species. | **By Species** is selected, and **Projection Type** is **Volume** or **Both** |
| `PRJ_CFS_BIO_STEM`, `PRJ_CFS_BIO_BARK`, `PRJ_CFS_BIO_BRANCH`, `PRJ_CFS_BIO_FOLIAGE` | CFS biomass of stems, bark, branches and foliage. | **Projection Type** is **CFS Biomass** or **Both** |
| `PRJ_MODE` | The projection mode of the row. | File Upload, when **Projection Mode** is selected |

The values use the same units as the **Yield Table** tab. An empty cell means the model produced no value for that row.

## Progress Log and Alert Log

Both logs are available for every finished projection. <!-- open-item: OI-014 --> For a Manual Input projection, open the **Progress Log** or **Alert Log** tab. For a File Upload projection, download the results; the ZIP file contains both logs.

### Progress Log

The Progress Log summarizes the run in a few lines:

| Line | What it tells you |
| --- | --- |
| "Projection Type: HCSV" | The input format of the projection. |
| "Processed N polygons..." | The number of polygons the run processed. |
| "Processing summary: ..." | How many polygons projected successfully and how many failed to project. |
| "Generated N Alerts ..." | The total number of alerts. |
| "Alerts summary: ..." | The number of errors, warnings and information messages, and the number of polygons each one affects. |
| "Total Duration: ..." | How long the run took. <!-- open-item: OI-046 --> |

![The Progress Log tab of a completed Manual Input projection.](images/manual-input-progress-log.png)

The alert lines appear only when the alert counts are available. They match the breakdown shown when you point to the **Alert Count** tile.

### Alert Log

The Alert Log lists the messages the projection recorded: information, warnings and errors. <!-- open-item: OI-040 --> Each line has four parts, separated by " - ":

1. **Where the alert applies.** The polygon feature ID, followed by ":" and the layer ID when the alert concerns a layer. When it concerns a species, the species group and species code follow, for example `9197600000:1:PL PL`. A line that starts with "-" applies to the whole projection.
2. **Severity.** One letter, as shown in the table below.
3. **Code.** "SUCCESS", or a code that names the kind of problem, for example "INVALIDSITEINFO".
4. **Message.** What happened, in words. <!-- open-item: OI-047 -->

| Letter | Severity |
| --- | --- |
| I | Information |
| S | Status |
| W | Warning |
| E | Error |
| F | Fatal error |

For example, "9197600000:1:PL PL - W SUCCESS - CC was not supplied. Using a default CC of 50% for this (leading) species (Interior)" is a warning for species PL in layer 1 of polygon 9197600000. The projection went ahead with a default crown closure (CC) of 50%.

![The Alert Log tab of a completed Manual Input projection.](images/manual-input-alert-log.png)

The lines at the top that start with "-" describe settings that apply to every polygon, for example "BACK GROW has been disabled. No projection will occur prior to Reference Year for any polygon." These lines do not mean that something went wrong. <!-- open-item: OI-041 -->

A polygon with at least one error (E) counts as failed to project. Problems in the input files appear as error lines with the code "INVALIDSITEINFO". [Common validation messages](04-projection-inputs.md#common-validation-messages) explains the messages you meet most often and how to fix them.

## Debug Log

The Debug Log is a detailed record of the processing steps the model performs, with the time of each step and the name of each routine. It is meant for investigating a problem with a projection. It is produced only when **Debug Mode** is **On** for the run. You set Debug Mode in the **Report Settings** panel (see [Report Settings](05-projection-parameters.md#report-settings)).

Debug Mode is available only for a projection of a single polygon: <!-- open-item: OI-039 -->

- **Manual Input** projections describe one polygon, so you can always turn on Debug Mode.
- **File Upload** projections allow Debug Mode only when the polygon file contains one polygon. Otherwise the setting is not available, and the panel shows "Debug Mode is only available for single-polygon file uploads."

The application shows "Enabling Debug Mode will increase overall projection processing time". Turn it on only when you need the Debug Log.

For a Manual Input projection run with Debug Mode on, a **Debug Log** tab appears when the projection is **Ready**. If the run produced no debug output, the tab shows "No debug log was produced for this projection." For a File Upload projection, the ZIP file contains the Debug Log.

## Printing and downloading

### Printing

**Print** is available for Manual Input projections. It appears to the right of the tabs when the **Yield Table**, **Progress Log**, **Alert Log** or **Debug Log** tab is open.

1. Open the tab you want to print.
2. Select **Print**.

The application prints the content of the open tab. For the **Yield Table** tab, it prints the formatted yield table shown on the screen. If the tab is empty, **Print** is greyed out, or the application shows "No data available to print."

### Downloading

You can download results in these ways:

- **From a Manual Input projection.** Open one of the result tabs and select **Download**. Choose the name of the open tab, for example **Yield Table**, to download that tab only. Choose **ZIP of All Files** to download all the results.
- **From a File Upload projection.** Select **Download** at the top right of the page, then choose **ZIP of All Files**. This button appears only when the projection is **Ready**.
- **From the projection list.** Select **Download** in the actions menu of a **Ready** or **Failed** projection, or select several projections and use the bulk action bar. See [Working with several projections](03-managing-projections.md#working-with-several-projections). <!-- open-item: OI-010 -->

![The Download menu of a completed File Upload projection.](images/file-upload-download-menu.png)

When you download a single tab, you get one file:

| Tab | File |
| --- | --- |
| **Yield Table** | The CSV yield table, `YieldTable.csv`. You get the CSV file, not the formatted text shown in the tab. |
| **Progress Log** | `ProgressLog.txt` |
| **Alert Log** | The Alert Log text file, as in the ZIP file. |
| **Debug Log** | `DebugLog.txt` |

If the open tab is empty, **Download** is greyed out, or the application shows "No data available to download."

When you download all files, you get one ZIP file. For a Manual Input projection, the file name is the report title followed by `_All_Files.zip`, with spaces replaced by underscores. <!-- open-item: OI-045 --> When the download finishes, the application shows "Download Complete". The ZIP file contains:

| File | Contents | Included |
| --- | --- | --- |
| `YieldTable.csv` | The CSV yield table. | Always |
| `YieldTable.txt` | The formatted yield table shown in the **Yield Table** tab. | Manual Input only |
| `ProgressLog.txt` | The Progress Log. | Always |
| `ErrorLog.txt` | The Alert Log. | Always |
| `DebugLog.txt` | The Debug Log. | When Debug Mode was on |
| `parameters.json` | The parameters used for the run. | Always |


### Output formats

The application always produces the yield table in CSV format. Manual Input projections also produce the formatted text yield table. You cannot choose another output format in the application.
