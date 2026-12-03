# Projection inputs

This chapter explains how to describe the stands you want to project, either on screen with Manual Input or in two files with File Upload. It lists every field and every file column the application accepts, the rules each must meet, and the messages you see when an input breaks a rule. Read it before you create a projection or prepare input files.

## Input modes

A projection describes its stands in one of two input modes. You choose the mode when you create the projection (see [Creating a projection](03-managing-projections.md#creating-a-projection)).

| Input mode | What you provide | Choose it when |
| --- | --- | --- |
| **Manual Input** | One stand, entered in panels on screen: up to six species, the site and the stand density. | You want to project a single stand and you have its attributes at hand. |
| **File Upload** | A polygon file and a layer file, in comma-separated values (CSV) format. | You want to project many polygons, polygons with more than one layer, or inventory data you already hold in files. |

Manual Input describes one polygon with one primary layer. The application builds the polygon and layer records from your entries, so you do not need to prepare files. File Upload accepts any number of polygons, each with one or more layers, and gives you access to every input column. <!-- open-item: OI-014 -->

Each mode also has its own parameter panels, such as **Report Details** and **Report Settings**. [Projection parameters](05-projection-parameters.md#about-parameters) describes them.

## Manual Input

In Manual Input, the projection page shows its panels in this order: **Report Details**, **Species Information**, **Site Information**, **Stand Information** and **Report Settings**. This chapter covers the three panels that describe the stand. [Report Details](05-projection-parameters.md#report-details) and [Report Settings](05-projection-parameters.md#report-settings) cover the others.

You complete the panels in order:

1. Enter the values in the open panel. The panel shows the label **Editing** in its title bar.
2. Select **Next**. The application checks the values, saves the projection and opens the next panel.
3. To discard the changes you made since you last selected **Next**, select **Cancel**. If you made changes, the **Unsaved Changes** dialog asks you to confirm.

To change a panel you already completed, select **Edit** in its title bar. The panels after it close, and you must select **Next** in each of them again.

### Species Information

The **Species Information** panel lists the species in the stand and the percentage of each. You can add up to six species.

| Field | What to enter | Valid values or range | Default |
| --- | --- | --- | --- |
| **Species % Derived By:** | How the species percentages were derived. | **Volume** or **Basal Area** | **Volume** |
| **Add Species** | Opens the **Select Species for Calculation** dialog, where you choose the species. | Up to 6 species, from the 32 species the dialog lists | None |
| **Percentage** | The percentage of the stand that the species makes up, one field per species. | 0 to 100, with one decimal place. The species must total 100.0%. | 0.0 |

The choice in **Species % Derived By:** also sets which other fields you can use:

- **Volume** describes the stand as a Forest Inventory Planning (FIP) inventory. The **Site Indices** table accepts values for the leading species only, and **Stand Information** accepts a crown closure.
- **Basal Area** describes the stand as a Vegetation Resources Inventory (VRI) inventory. The **Site Indices** table accepts values for every species, and **Stand Information** accepts a basal area and trees per hectare.

To add species:

1. Select **Add Species**. The **Select Species for Calculation** dialog opens.
2. To find a species, enter part of its name, species group or code in **Search**.
3. Select each species you want. The dialog shows how many you selected, for example "2 Selected". Select a selected species again to remove it.
4. Select **Confirm**.

![The Add Species dialog with Lodgepole Pine and White Spruce selected.](images/manual-input-add-species.png)

The dialog lists each species with its **Species Name**, **Species Group** and **Site Species** code. When six species are selected, you cannot select more until you remove one.

Each species appears as a card that shows its name, **Species Group** and **Site Species**. Enter the percentage in the card's **Percentage** field, or use the arrows, which change the value by 5. To remove a species, select **Delete** on its card. When you leave a percentage field, the application lists the species in order of percentage, highest first. The species with the highest percentage is the leading species.

![The Species Information panel with the percentage of each species entered.](images/manual-input-species.png)

The **Species Summary** table totals the percentages by species group. Below the cards, **Total Species Percentage** shows the total for the stand. If the total is not exactly 100.0%, the panel shows "Percentages must add up to 100%", and **Next** does not complete the panel.

![The Species Information panel showing the message for species percentages that do not add up to 100%.](images/validation-species-total.png)

### Site Information

The **Site Information** panel describes the site of the stand. Its **Site Indices** table has one row for each species you entered with a percentage greater than 0, in order of percentage, highest first. A species left at 0.0% has no row. <!-- open-item: OI-057 -->

| Field | What to enter | Valid values or range | Default |
| --- | --- | --- | --- |
| **BEC Zone (Required)** | The Biogeoclimatic Ecosystem Classification (BEC) zone of the stand. | AT, BG, BWBS, CDF, CWH, ESSF, ICH, IDF, MH, MS, PP, SBPS, SBS or SWB, each shown with its name | None |
| **Eco Zone** | The Canadian Forest Service (CFS) eco zone of the stand. Optional. | **Boreal Cordillera**, **Boreal Plains**, **Montane Cordillera**, **Pacific Maritime** or **Taiga Plains** | None |
| **Site Index:** | Whether you supply the site index, or the application computes it from age and height. | **Supplied** or **Computed** | **Computed** |

The **Site Indices** table has these columns:

| Column | What to enter | Valid values or range | Default |
| --- | --- | --- | --- |
| **Site Species** | Shows the species code of the row. You cannot change it. | Not applicable | Not applicable |
| **Computed Value** | Which of the three values the application calculates. That field shows "Calc." and you cannot enter it. | **Height in Meters**, **BHA Site Index** or **Total Age** | **BHA Site Index** |
| **Age** | Whether the age is a total age or a breast height age, and the age in years. | **Total Age** or **Breast Height Age**; 0 to 500, whole years | **Total Age**, 60 |
| **Height in Meters** | The height of the species, in metres. | 0.00 to 99.90 | 17.00 |
| **BHA Site Index** | The site index at breast height age (BHA) 50, in metres. | 0.00 to 60.00 | 16.30 when **Site Index:** is **Supplied** |

Which cells you can enter depends on your choices:

- With **Computed**, you enter the two values that **Computed Value** does not name. Neither may be blank or zero. If **Computed Value** is **Total Age**, the age type is **Total Age**.
- With **Supplied**, you enter only **BHA Site Index**. The other cells show "N/A".
- With **Volume** in **Species Information**, only the first row, the leading species, accepts values. The other rows show "N/A".
- With **Basal Area** in **Species Information**, every row accepts values.

![The Site Information panel with a BEC zone chosen and the site index defaults.](images/manual-input-site.png)

On a narrow screen, the table shows one card per species, with the same fields. The age choices there read **Total** and **Breast Height**.

### Stand Information

The **Stand Information** panel describes the density of the stand. Which fields you can enter depends on **Species % Derived By:** and **Site Index:**. A field you cannot use shows "N/A".

| Field | What to enter | Valid values or range | Default |
| --- | --- | --- | --- |
| **Percent Stockable Area** | The percentage of the area that can support trees. Optional. | Whole numbers greater than 0 and up to 100 | Blank: "A default will be calculated when the model is run" |
| **Crown Closure Percent** | The percentage of the ground covered by tree crowns. Optional. Available only with **Volume** and **Computed**. | Whole numbers 0 to 100 | Blank: "A default will be calculated when the model is run" |
| **Basal Area (m2/ha)** | The basal area, in square metres per hectare. Available only with **Basal Area** and **Computed**. | 0.1000 to 250.0000 <!-- open-item: OI-059 --> | 10.0000 |
| **Tree Per Hectare** | The number of trees per hectare (TPH). Available only with **Basal Area** and **Computed**. <!-- open-item: OI-028 --> | 0.10 to 9999.90 | 1000.00 |
| **Min DBH Limit** | Shown for information. The stand values are for trees of 7.5 cm DBH and larger. You cannot change it. | 7.5 cm+ | 7.5 cm+ |

With **Supplied**, the panel shows "Density Measurements cannot be supplied without an Age." below **Basal Area (m2/ha)**.

![The Stand Information panel with its defaults.](images/manual-input-stand.png)

When you select **Next**, the application compares the basal area and trees per hectare with the height of the leading species, the BEC zone and the minimum diameter at breast height (DBH) of 7.5 cm. If a value looks unlikely, a **Confirm** dialog asks whether to proceed. Select **Continue** to keep the value, or **Cancel** to change it. [Common validation messages](#common-validation-messages) lists these dialogs.

The Manual Input ranges in this section are narrower than the ranges the projection itself accepts from files. <!-- open-item: OI-016 -->

## File Upload

In File Upload, the projection page shows its panels in this order: **Report Details**, **Minimum DBH Limit by Species Group**, **File Upload** and **Report Settings**. In the **File Upload** panel, you attach two files:

- a polygon file, under **Select Polygon File**, with one row per polygon;
- a layer file, under **Select Layer File**, with one row per layer.

To attach a file:

1. Drag the file onto the area under **Select Polygon File** or **Select Layer File**, or select **Browse Files** and choose the file.
2. Wait while the application checks and uploads the file. The file name then appears below the area.

![The File Upload panel with a polygon file and a layer file attached.](images/file-upload-files.png)

Attaching a file to an area that already has one replaces it. To remove a file, select the delete icon beside its name, then confirm in the **Remove File?** dialog, which asks "Do you wish to remove polygon file: *name* from this projection?" (or "layer file"). You need both files to run the projection.

Each file must meet these rules:

| Rule | Requirement |
| --- | --- |
| Type | A CSV file, with values separated by commas. Files such as spreadsheets, ZIP files, PDF files and images are rejected. |
| Name | Ends in `.csv`. Up to 255 characters, with no `/`, `\`, `:` or `..`. A name with the extension of a program, spreadsheet, web page, image, PDF or ZIP file before `.csv`, such as `.xlsx.csv` or `.exe.csv`, is rejected. A name with control characters is also rejected. Any other name is accepted, for example `VDYP7_INPUT_POLY.csv` and `VDYP7_INPUT_LAYER.csv`. |
| Size | Not empty, and no larger than the maximum upload size. <!-- open-item: OI-017 --> |
| Header row | The first line lists the column names, exactly as [Polygon file](#polygon-file) and [Layer file](#layer-file) give them, in the same order. Names are case sensitive, and each name may appear only once. |
| Columns | The polygon file has all 43 columns. The layer file has the first 38 columns, and may leave out the optional columns at the end. |

Always include the header row. <!-- open-item: OI-018 --> If you leave out optional layer columns, leave out only columns at the end of the row, and keep the others in the order shown. <!-- open-item: OI-019 -->

Every column in the header must be present, but a cell may be blank unless the tables below mark the column as required. Blank lines are ignored. Rows whose `FEATURE_ID` is blank or `-9` are skipped.

## Polygon file

The polygon file has one row per polygon. A cell marked "`NA` allowed" treats the text `NA` (in any case) as blank. In other columns, `NA` is read as a value.

| # | Column | Required | What it holds | Valid values |
| --- | --- | --- | --- | --- |
| 1 | `FEATURE_ID` | Yes | The identifier of the polygon. Layer rows refer to it. | A whole number. Give each polygon its own value: the application does not check this, and a polygon that repeats a `FEATURE_ID` receives no layers. |
| 2 | `MAP_ID` | No | The map sheet of the polygon. | Text. Only the first 7 characters are kept. Blank becomes `UNKNOWN`. |
| 3 | `POLYGON_NUMBER` | No | The polygon number on the map sheet. | A whole number |
| 4 | `ORG_UNIT` | No | The organization unit. | Any text. Not used in the projection. |
| 5 | `TSA_NAME` | No | The timber supply area (TSA) name. | Any text. Not used in the projection. |
| 6 | `TFL_NAME` | No | The tree farm licence (TFL) name. | Any text. Not used in the projection. |
| 7 | `INVENTORY_STANDARD_CODE` | Yes <!-- open-item: OI-020 --> | The inventory standard of the data. | `F` (FIP), `V` (VRI), `I` (processed as `F`) or `Unknown`, exactly as shown |
| 8 | `TSA_NUMBER` | No | The TSA number. | Any text. Not used in the projection. |
| 9 | `SHRUB_HEIGHT` | No | The shrub height. | A number, `NA` allowed. Not used in the projection. |
| 10 | `SHRUB_CROWN_CLOSURE` | No | The percentage of shrub cover. | A whole number, `NA` allowed |
| 11 | `SHRUB_COVER_PATTERN` | No | The shrub cover pattern. | Any text, `NA` allowed. Not used in the projection. |
| 12 | `HERB_COVER_TYPE_CODE` | No | The herb cover type. | Any text. Not used in the projection. |
| 13 | `HERB_COVER_PCT` | No | The percentage of herb cover. | A whole number, `NA` allowed |
| 14 | `HERB_COVER_PATTERN_CODE` | No | The herb cover pattern. | Any text, `NA` allowed. Not used in the projection. |
| 15 | `BRYOID_COVER_PCT` | No | The percentage of bryoid cover. | A whole number, `NA` allowed |
| 16 | `BEC_ZONE_CODE` | Yes | The BEC zone of the polygon. | `AT`, `BG`, `BWBS`, `CDF`, `CWH`, `ESSF`, `ICH`, `IDF`, `MH`, `MS`, `PP`, `SBPS`, `SBS` or `SWB`. `BAFA`, `CMA` and `IMA` are processed as `AT`. Only the first 4 characters are kept. <!-- open-item: OI-021 --> |
| 17 | `CFS_ECOZONE` | No | The CFS eco zone number. | `1` to `14` (see the list below), or `-9` for unknown. Blank means unknown. |
| 18 | `PRE_DISTURBANCE_STOCKABILITY` | No | The percentage of the polygon area that can support trees. | 0 to 100. Blank or 0: the application calculates a default. |
| 19 | `YIELD_FACTOR` | No | The factor applied to projected yields. | 0 to 10. 0 is processed as 1.0. Blank: the application estimates it. |
| 20 | `NON_PRODUCTIVE_DESCRIPTOR_CD` | No | The non-productive descriptor of the polygon. | Text. Only the first 5 characters are kept. |
| 21 | `BCLCS_LEVEL1_CODE` | No | B.C. Land Cover Classification Scheme (BCLCS) level 1. | Any text. Not used in the projection. |
| 22 | `BCLCS_LEVEL2_CODE` | No | BCLCS level 2. | Any text. Not used in the projection. |
| 23 | `BCLCS_LEVEL3_CODE` | No | BCLCS level 3. | Any text. Not used in the projection. |
| 24 | `BCLCS_LEVEL4_CODE` | No | BCLCS level 4. | Any text. Not used in the projection. |
| 25 | `BCLCS_LEVEL5_CODE` | No | BCLCS level 5. | Any text. Not used in the projection. |
| 26 | `PHOTO_ESTIMATION_BASE_YEAR` | No | The reference year of the inventory data. <!-- open-item: OI-027 --> | A year from 1400 to 2500 |
| 27 | `REFERENCE_YEAR` | No | Used as the reference year when `PHOTO_ESTIMATION_BASE_YEAR` is blank. | A year from 1400 to 2500 |
| 28 | `PCT_DEAD` | No | The percentage of the stockable area that is dead. | 0 to 100, `NA` allowed |
| 29 | `NON_VEG_COVER_TYPE_1` | No | The first non-vegetated cover type. | `LA` (water), `ES` (exposed soil) or `BU` (burned area). Any other text, including `NA`, is processed as other cover. <!-- open-item: OI-029 --> |
| 30 | `NON_VEG_COVER_PCT_1` | No | The percentage of the first non-vegetated cover type. | A whole number from 0 to 100, `NA` allowed |
| 31 | `NON_VEG_COVER_PATTERN_1` | No | The pattern of the first non-vegetated cover type. | Any text, `NA` allowed. Not used in the projection. |
| 32 | `NON_VEG_COVER_TYPE_2` | No | The second non-vegetated cover type. | As for `NON_VEG_COVER_TYPE_1` |
| 33 | `NON_VEG_COVER_PCT_2` | No | The percentage of the second non-vegetated cover type. | A whole number from 0 to 100, `NA` allowed |
| 34 | `NON_VEG_COVER_PATTERN_2` | No | The pattern of the second non-vegetated cover type. | Any text, `NA` allowed. Not used in the projection. |
| 35 | `NON_VEG_COVER_TYPE_3` | No | The third non-vegetated cover type. | As for `NON_VEG_COVER_TYPE_1` |
| 36 | `NON_VEG_COVER_PCT_3` | No | The percentage of the third non-vegetated cover type. | A whole number from 0 to 100, `NA` allowed |
| 37 | `NON_VEG_COVER_PATTERN_3` | No | The pattern of the third non-vegetated cover type. | Any text, `NA` allowed. Not used in the projection. |
| 38 | `LAND_COVER_CLASS_CD_1` | No | The first land cover class. | Any text. Not used in the projection. |
| 39 | `LAND_COVER_PCT_1` | No | The percentage of the first land cover class. | A whole number from 0 to 100, `NA` allowed. Not used in the projection. |
| 40 | `LAND_COVER_CLASS_CD_2` | No | The second land cover class. | Any text. Not used in the projection. |
| 41 | `LAND_COVER_PCT_2` | No | The percentage of the second land cover class. | A whole number from 0 to 100, `NA` allowed. Not used in the projection. |
| 42 | `LAND_COVER_CLASS_CD_3` | No | The third land cover class. | Any text. Not used in the projection. |
| 43 | `LAND_COVER_PCT_3` | No | The percentage of the third land cover class. | A whole number from 0 to 100, `NA` allowed. Not used in the projection. |

The polygon row must also meet these rules:

- `SHRUB_CROWN_CLOSURE`, `HERB_COVER_PCT` and `BRYOID_COVER_PCT` must not total more than 100.
- `NON_VEG_COVER_PCT_1`, `NON_VEG_COVER_PCT_2` and `NON_VEG_COVER_PCT_3` must not total more than 100.
- If `PRE_DISTURBANCE_STOCKABILITY` is blank or 0, the application calculates a default. For a polygon with a dead layer, the default is 85%. Otherwise, for a VRI polygon (`V`), it calculates the default from the crown closure and the cover percentages, and cannot do so when a cover type is given without its percentage. For other inventory standards, it calculates the default from the crown closure.

The `CFS_ECOZONE` numbers are: 1 Arctic Cordillera, 2 Northern Arctic, 3 Southern Arctic, 4 Taiga Plains, 5 Taiga Shield, 6 Boreal Shield, 7 Atlantic Maritime, 8 Mixedwood Plains, 9 Boreal Plains, 10 Prairies, 11 Taiga Cordillera, 12 Boreal Cordillera, 13 Pacific Maritime and 14 Montane Cordillera.

A number in a column that expects a whole number, or text in a column that expects a number, causes an error for the polygon. <!-- open-item: OI-025 -->

## Layer file

The layer file has one row per layer. A polygon can have several layers, and each layer can have up to six species. As in the polygon file, "`NA` allowed" means the text `NA` is treated as blank. Columns 39 to 51 are optional: they may be left out of the file (see [File Upload](#file-upload)).

| # | Column | Required | What it holds | Valid values |
| --- | --- | --- | --- | --- |
| 1 | `FEATURE_ID` | Yes | The `FEATURE_ID` of the polygon the layer belongs to. | A whole number that appears in the polygon file |
| 2 | `TREE_COVER_LAYER_ESTIMATED_ID` | No | The inventory identifier of the layer. | Any text. Not used in the projection. |
| 3 | `MAP_ID` | No | The map sheet of the polygon. | Any text. Not used in the projection. |
| 4 | `POLYGON_NUMBER` | No | The polygon number. | A whole number. Not used to link the layer to its polygon. |
| 5 | `LAYER_LEVEL_CODE` | Yes | The identifier of the layer within its polygon. | Text. Only the first character is kept, and it must be unique within the polygon. <!-- open-item: OI-023 --> |
| 6 | `VDYP7_LAYER_CD` | No | The type of the layer. | `P` (primary), `V` (veteran), `R` (residual), `Y` (regeneration) or `D` (dead). If blank and `LAYER_LEVEL_CODE` is one of these letters, that letter sets the type. <!-- open-item: OI-025 --> |
| 7 | `LAYER_STOCKABILITY` | No | The percentage of the area that can support trees in this layer. | 0 to 100, `NA` allowed |
| 8 | `FOREST_COVER_RANK_CODE` | No | The rank of the layer. `1` marks the rank 1 layer. | Text, `NA` allowed. Only the first character is kept. |
| 9 | `NON_FOREST_DESCRIPTOR_CODE` | No | The non-forest descriptor of the layer. | Text. Only the first 5 characters are kept. `NSR` suppresses per-hectare yields; for FIP data, so does `NC`. |
| 10 | `EST_SITE_INDEX_SPECIES_CD` | No | The species code that `ESTIMATED_SITE_INDEX` applies to. | A species code (see [Species codes](#species-codes)). Only the first 3 characters are kept. <!-- open-item: OI-023 --> |
| 11 | `ESTIMATED_SITE_INDEX` | No | The estimated site index of that species, in metres. | 0 or more, `NA` allowed |
| 12 | `CROWN_CLOSURE` | No | The percentage of ground covered by tree crowns. | A whole number from 0 to 100, `NA` allowed. If blank for the primary layer, the application may use a default for the leading species. |
| 13 | `BASAL_AREA_75` | No | The basal area of trees 7.5 cm DBH and larger, in square metres per hectare. | 0 or more, `NA` allowed. Rounded to 5 decimal places. |
| 14 | `STEMS_PER_HA_75` | No | Trees per hectare, 7.5 cm DBH and larger. | 0 or more, `NA` allowed. Rounded to 2 decimal places. |
| 15 | `SPECIES_CD_1` | No | The code of species 1. | A species code, `NA` allowed |
| 16 | `SPECIES_PCT_1` | No | The percentage of species 1 in the layer. | 0 to 100, `NA` allowed. Rounded to 1 decimal place. |
| 17 | `SPECIES_CD_2` | No | The code of species 2. | As for `SPECIES_CD_1` |
| 18 | `SPECIES_PCT_2` | No | The percentage of species 2. | As for `SPECIES_PCT_1` |
| 19 | `SPECIES_CD_3` | No | The code of species 3. | As for `SPECIES_CD_1` |
| 20 | `SPECIES_PCT_3` | No | The percentage of species 3. | As for `SPECIES_PCT_1` |
| 21 | `SPECIES_CD_4` | No | The code of species 4. | As for `SPECIES_CD_1` |
| 22 | `SPECIES_PCT_4` | No | The percentage of species 4. | As for `SPECIES_PCT_1` |
| 23 | `SPECIES_CD_5` | No | The code of species 5. | As for `SPECIES_CD_1` |
| 24 | `SPECIES_PCT_5` | No | The percentage of species 5. | As for `SPECIES_PCT_1` |
| 25 | `SPECIES_CD_6` | No | The code of species 6. | As for `SPECIES_CD_1` |
| 26 | `SPECIES_PCT_6` | No | The percentage of species 6. | As for `SPECIES_PCT_1` |
| 27 | `EST_AGE_SPP1` | No | The total age of species 1, in years. | A whole number from 0 to 2000. `NA` is not accepted. <!-- open-item: OI-022 --> |
| 28 | `EST_HEIGHT_SPP1` | No | The height of species 1, in metres. | 0 to 150. `NA` is not accepted. <!-- open-item: OI-022 --> |
| 29 | `EST_AGE_SPP2` | No | The total age of species 2, in years. | A whole number from 0 to 2000, `NA` allowed |
| 30 | `EST_HEIGHT_SPP2` | No | The height of species 2, in metres. | 0 to 150, `NA` allowed |
| 31 | `ADJ_IND` | No | The adjustment indicator. | Text, `NA` allowed. Not used in the projection. |
| 32 | `LOREY_HEIGHT_75` | No | A Lorey height adjustment value, 7.5 cm and larger. | A number, `NA` allowed. Not used in the projection. |
| 33 | `BASAL_AREA_125` | No | A basal area adjustment value, 12.5 cm and larger. | A number, `NA` allowed. Not used in the projection. |
| 34 | `WS_VOL_PER_HA_75` | No | A whole stem volume adjustment value, 7.5 cm and larger. | A number, `NA` allowed. Not used in the projection. |
| 35 | `WS_VOL_PER_HA_125` | No | A whole stem volume adjustment value, 12.5 cm and larger. | A number, `NA` allowed. Not used in the projection. |
| 36 | `CU_VOL_PER_HA_125` | No | A close utilization volume adjustment value, 12.5 cm and larger. | A number, `NA` allowed. Not used in the projection. |
| 37 | `D_VOL_PER_HA_125` | No | A close utilization volume net of decay adjustment value, 12.5 cm and larger. | A number, `NA` allowed. Not used in the projection. |
| 38 | `DW_VOL_PER_HA_125` | No | A close utilization volume net of decay and waste adjustment value, 12.5 cm and larger. | A number, `NA` allowed. Not used in the projection. |
| 39 | `EST_AGE_SPP3` | No (optional column) | The total age of species 3, in years. | A whole number from 0 to 2000, `NA` allowed |
| 40 | `EST_HEIGHT_SPP3` | No (optional column) | The height of species 3, in metres. | 0 to 150, `NA` allowed |
| 41 | `EST_AGE_SPP4` | No (optional column) | The total age of species 4, in years. | A whole number from 0 to 2000, `NA` allowed |
| 42 | `EST_HEIGHT_SPP4` | No (optional column) | The height of species 4, in metres. | 0 to 150, `NA` allowed |
| 43 | `EST_AGE_SPP5` | No (optional column) | The total age of species 5, in years. | A whole number from 0 to 2000, `NA` allowed |
| 44 | `EST_HEIGHT_SPP5` | No (optional column) | The height of species 5, in metres. | 0 to 150, `NA` allowed |
| 45 | `EST_AGE_SPP6` | No (optional column) | The total age of species 6, in years. | A whole number from 0 to 2000, `NA` allowed |
| 46 | `EST_HEIGHT_SPP6` | No (optional column) | The height of species 6, in metres. | 0 to 150, `NA` allowed |
| 47 | `EST_SITE_INDEX_SPP2` | No (optional column) | The site index of species 2, in metres. | 0 or more, `NA` allowed |
| 48 | `EST_SITE_INDEX_SPP3` | No (optional column) | The site index of species 3, in metres. | 0 or more, `NA` allowed |
| 49 | `EST_SITE_INDEX_SPP4` | No (optional column) | The site index of species 4, in metres. | 0 or more, `NA` allowed |
| 50 | `EST_SITE_INDEX_SPP5` | No (optional column) | The site index of species 5, in metres. | 0 or more, `NA` allowed |
| 51 | `EST_SITE_INDEX_SPP6` | No (optional column) | The site index of species 6, in metres. | 0 or more, `NA` allowed |

The application checks the format of some columns that it does not use in the projection. Text in `POLYGON_NUMBER` or in columns 32 to 38 of the layer file is an error for the polygon, like text in any other number column.

### Species entries

Each layer row has six species entries: a code in `SPECIES_CD_n` and a percentage in `SPECIES_PCT_n`, with the age, height and site index of the same species in the matching `EST_` columns. The application reads the entries in this way:

- An entry with a blank or `NA` percentage is ignored, even if it has a code.
- An entry with no code (blank or `NA`) and a percentage of 0 is ignored.
- An entry with no code and a percentage greater than 0 is an error: the species is missing a name.
- An entry with a code and a percentage of 0 is kept as a species of the layer.
- The percentages of the entries kept must not increase from one entry to the next. List the species from the highest percentage to the lowest.
- The ranges for age (0 to 2000) and height (0 to 150) apply to the entries kept.

The percentages of a layer should total 100. If the total differs from 100 by 1 or less, the application adjusts it. A total below 100 is made up on the leading species group, and a total above 100 is taken from a species near the end of the list. If the total differs by more than 1, the layer is not projected, and the **Alert Log** reports the total.

If the same species code appears twice in a layer, the application combines the two entries and adds a warning to the **Alert Log**.

### Species codes

The species codes in the layer file are not case sensitive. The application accepts 142 codes, each of which belongs to one of 16 species groups. The **Select Species for Calculation** dialog in Manual Input offers 32 of them.

| Species group | Species codes accepted |
| --- | --- |
| AC | A, AC, ACB, ACT, AD, AH, AX, COT, CT |
| AT | AT |
| B | ABAL, ABCO, B, BA, BAC, BAI, BB, BC, BG, BL, BM, BN, BP |
| C | C, CI, CP, CW, IG, IS, J, JR, OA, OB, OC |
| D | D, DG, DM, DR |
| E | BI, BV, E, EA, EB, EE, EP, ES, EW, EXP, K, KC, ME, U, UA, UP, V, VB, VP, VS, VV, W, WA, WB, WD, WI, WP, WS, WT, XH, Z, ZH |
| F | DF, F, FD, FDC, FDI, X, XC, ZC |
| H | H, HM, HW, HWC, HWI, HXM, T, TW |
| L | L, LA, LE, LT, LW |
| MB | G, GP, GR, M, MB, MN, MR, MS, MV, OD, OE, OF, OG, Q, QE, QG, R, RA |
| PA | PA, PF |
| PL | P, PJ, PL, PLC, PLI, PXJ |
| PW | PM, PR, PS, PW |
| PY | PV, PY |
| S | S, SA, SB, SE, SI, SN, SS, SW, SX, SXB, SXE, SXL, SXS, SXW, SXX |
| Y | CY, Y, YC, YP |

A code that is not in this table is an error for the polygon.

## How the two files fit together

The application joins the two files by `FEATURE_ID`. Each layer row belongs to the polygon row with the same `FEATURE_ID`. `MAP_ID` and `POLYGON_NUMBER` in the layer file are not used for the join.

Follow these rules across the two files:

- **Sort both files by `FEATURE_ID`, smallest first.** The application reads both files in step, so the layers of each polygon must come together and in the same order as the polygons.
- **Give each layer of a polygon its own `LAYER_LEVEL_CODE`.** A second layer with the same code in the same polygon is an error.
- **Identify the primary layer.** The application uses the layer whose `VDYP7_LAYER_CD` is `P`. If there is none, it uses the layer whose `FOREST_COVER_RANK_CODE` is `1`. If there is neither, it chooses a layer and adds a warning to the **Alert Log**. A polygon should have only one rank 1 layer; a second one causes a warning.
- **Keep layer stockability within polygon stockability.** A `LAYER_STOCKABILITY` greater than the polygon's `PRE_DISTURBANCE_STOCKABILITY` causes an error message.

A layer row whose `FEATURE_ID` matches no polygon, or that is out of order, is skipped and not projected. <!-- open-item: OI-026 -->

The application checks each polygon with its layers on its own. If a polygon or one of its layers breaks a rule, the application skips that polygon, reports the problem in the **Alert Log**, and projects the other polygons. [Progress Log and Alert Log](06-projection-outputs.md#progress-log-and-alert-log) explains how to read the log.

## Common validation messages

The application checks your inputs at three points: when you select **Next** in a Manual Input panel, when you attach a file, and when the projection runs. The tables below list the messages you meet most often.

### Manual Input messages

These messages appear in the panel, or in a **Confirm** dialog, when you select **Next**. In the examples, `PL` stands for the species code of the row.

| Message as shown | What it means | How to fix it |
| --- | --- | --- |
| "Percentages must add up to 100%" | The species percentages do not total exactly 100.0%. | Change the percentages until **Total Species Percentage** is 100.0%. |
| "Please enter a value between 0 and 100" | A species percentage is outside the range. | Enter a percentage from 0 to 100. |
| "Please select a BEC Zone" | **BEC Zone (Required)** is empty. | Choose a BEC zone. |
| "The species 'PL' must have Age/Height in Meters values supplied" | With **Computed**, a value the application needs to compute the site index is blank or zero. | Enter the age and height, or the values the **Computed Value** choice needs. |
| "The species 'PL' must have an BHA Site Index value supplied" | The **BHA Site Index** for the species is blank or zero. | Enter the site index, or choose a different **Computed Value**. |
| "'Age' must range from 0 and 500" | An age is outside the range. | Enter an age from 0 to 500. |
| "'Height in Meters' must range from 0.00 and 99.90" | A height is outside the range. | Enter a height from 0.00 to 99.90. |
| "'BHA Site Index' must range from 0.00 and 60.00" | A site index is outside the range. | Enter a site index from 0.00 to 60.00. |
| "'Percent Stockable Area' must be greater than 0 and no more than 100" | **Percent Stockable Area** is 0 or more than 100. | Enter a whole number from 1 to 100, or leave the field blank. |
| "'Crown Closure' must range from 0 and 100" | **Crown Closure Percent** is outside the range. | Enter a whole number from 0 to 100, or leave the field blank. |
| "'Basal Area' must range from 0.1000 and 250.0000" | **Basal Area (m2/ha)** is outside the range. | Enter a basal area from 0.1000 to 250.0000. |
| "'Trees per Hectare' must range from 0.10 and 9999.90" | **Tree Per Hectare** is outside the range. | Enter a value from 0.10 to 9999.90. |
| "Basal Area is above a likely maximum for the entered height. Do you wish to proceed?" | The basal area is high for the height of the leading species. | Select **Continue** to keep the value, or **Cancel** to change it. |
| "Trees/ha is less than a likely minimum for entered height. Do you wish to proceed?" | Trees per hectare is low for the basal area and height. | Select **Continue** to keep the value, or **Cancel** to change it. |
| "Trees/ha is above a likely maximum for entered height. Do you wish to proceed?" | Trees per hectare is high for the basal area and height. | Select **Continue** to keep the value, or **Cancel** to change it. |
| "Quadratic Mean Diameter of 5.0 cm is less than the required diameter of: 7.5 cm+", followed by "Modify one or both of Basal Area or Trees per Hectare." | The basal area and trees per hectare give an average diameter below 7.5 cm. The number in the message varies. | Select **Cancel**, then raise the basal area or lower the trees per hectare. |

### File Upload messages

These messages appear below the file area when you attach a file. The application does not keep a file that fails these checks.

| Message as shown | What it means | How to fix it |
| --- | --- | --- |
| "The Polygon file is empty. Please upload a file with data." or "The Layer file is empty. Please upload a file with data." | The file has no content. | Attach the file that holds your data. |
| "A Layer file was uploaded to the Polygon file area. Please upload a Polygon file." or "A Polygon file was uploaded to the Layer file area. Please upload a Layer file." | The header row belongs to the other file type. | Attach each file to its own area. |
| A message that starts with "Missing columns:", "Extra columns:" or "Mismatches:" and ends with "Please ensure the headers match the required order." | The header row does not match the expected column names or order. The message names up to two columns of each kind. | Correct the header row against [Polygon file](#polygon-file) or [Layer file](#layer-file). |
| "The Polygon file contains duplicate column names. Each column must have a unique name. Please fix the file and try again." (or the same for the Layer file) | A column name appears more than once, in any combination of upper and lower case. | Remove or rename the repeated column. |
| "The Polygon file has an incorrect number of columns. Expected 43 columns." | The first column name is not `FEATURE_ID`, and the row does not have 43 columns. | Add the header row, and check the number of columns. |
| "The Layer file has an incorrect number of columns. Expected between 38 and 51 columns." | The first column name is not `FEATURE_ID`, and the row does not have 38 to 51 columns. | Add the header row, and check the number of columns. |
| "Failed to upload the file. Please try again.", titled **File Upload Failed** | The server rejected the file. Causes include the file name, the file type, the size, a missing or incorrect header row, and content that is not text. <!-- open-item: OI-018 --> | Check the file against [File Upload](#file-upload), then attach it again. |

### Alert Log messages

The **Alert Log** reports problems the application finds in the input when the projection runs. Each line starts with the polygon, and where it applies the layer, that it concerns. In the messages below, words in italics stand for values the application fills in.

| Message as shown | What it means | How to fix it |
| --- | --- | --- |
| "Polygon *feature ID*: BEC Zone was not supplied" | `BEC_ZONE_CODE` is blank. | Enter a BEC zone code. |
| "Polygon *feature ID*: field "*field*" value "*value*" is either not a number or out of range. Must be between *low* and *high*, inclusive" | A value is outside the range for its column. | Correct the value. The table below gives the column for each field name. |
| "Polygon *feature ID*: field "*field*" value "*value*" is not a number" | A column that expects a number, or a whole number, holds something else. | Enter a number, or leave the cell blank. |
| "Polygon *feature ID*: field "*field*" value "*value*" is not a recognized value for this code" | `INVENTORY_STANDARD_CODE` or `CFS_ECOZONE` holds a value that is not on its list. | Use a value from the [Polygon file](#polygon-file) table. |
| "Polygon *feature ID*: layer with id "*layer*" contains an unrecognized species code "*code*"" | A species code, or `EST_SITE_INDEX_SPECIES_CD`, is not a known code. | Use a code from [Species codes](#species-codes). |
| "Polygon *feature ID*: layer with id "*layer*", species #*n*, is missing a name" | A species entry has a percentage greater than 0 but no code. | Enter the species code, or clear the percentage. |
| A message that ends "is larger than a preceding percentage" <!-- open-item: OI-024 --> | The species percentages of a layer increase from one entry to the next. | List the species from the highest percentage to the lowest. |
| "total percent is different from 100% by more than 1%; can't project (percent = *total*)" | The species percentages of a layer do not total 100, within 1. | Correct the percentages so that they total 100. |
| "Polygon *feature ID*: Layer "*layer*" has already been supplied" | Two layers of the polygon have the same `LAYER_LEVEL_CODE`. | Give each layer its own code. |
| A message that the layer is missing its layer level code <!-- open-item: OI-024 --> | `LAYER_LEVEL_CODE` is blank. | Enter a layer code. |
| "the stockability percentage "*layer value*" of layer exceeds that of the polygon "*polygon value*"" | `LAYER_STOCKABILITY` is greater than `PRE_DISTURBANCE_STOCKABILITY`. | Correct one of the two values. |
| "Polygon *feature ID*: other vegetation coverage percentages, in total, exceed 100%" | `SHRUB_CROWN_CLOSURE`, `HERB_COVER_PCT` and `BRYOID_COVER_PCT` total more than 100. | Correct the cover percentages. |
| "Polygon *feature ID*: non-vegetation coverage percentages, in total, exceed 100%" | The three `NON_VEG_COVER_PCT_n` values total more than 100. | Correct the cover percentages. |
| "Polygon *feature ID*: percent stockable was not supplied (blank or 0) and a default cannot be calculated because cover type "*type*" has no cover percent" | `PRE_DISTURBANCE_STOCKABILITY` is blank or 0, and a cover type has no percentage. | Enter the stockability, or the missing cover percentage. |
| "species "*code*" appears more than once in the layer definition" (warning) | The same species code appears twice in a layer. The application combines the entries. | Combine the entries yourself if this was not intended. |
| "CC was not supplied. Using a default CC of *n*% for this (leading) species (*region*)" (warning) | `CROWN_CLOSURE`, or **Crown Closure Percent** in Manual Input, was blank, so the application used a default. | No action is needed. Enter a crown closure to use your own value. |
| "no primary layer supplied in the input; choosing layer "*layer*"" (warning) | No layer is marked as primary or as rank 1. | Set `VDYP7_LAYER_CD` to `P`, or `FOREST_COVER_RANK_CODE` to `1`, on the primary layer. |

The field names in these messages correspond to file columns as follows:

| Field name in the message | Column |
| --- | --- |
| Feature ID, Feature Id | `FEATURE_ID` |
| Polygon Number | `POLYGON_NUMBER` |
| Shrub Height | `SHRUB_HEIGHT` |
| Percent Stockable | `PRE_DISTURBANCE_STOCKABILITY` |
| Yield Factor | `YIELD_FACTOR` |
| Reference Year | `PHOTO_ESTIMATION_BASE_YEAR`, or `REFERENCE_YEAR` when the first is blank |
| Year of Death | `REFERENCE_YEAR` |
| Percent Dead | `PCT_DEAD` |
| Shrub Crown Closure, Herb Cover Percent, Bryoid Cover Percent | `SHRUB_CROWN_CLOSURE`, `HERB_COVER_PCT`, `BRYOID_COVER_PCT` |
| Non Vegetation Cover Percentage #*n* | `NON_VEG_COVER_PCT_n` |
| Land Cover Percentage #*n* | `LAND_COVER_PCT_n` |
| Inventory Standard Code | `INVENTORY_STANDARD_CODE` |
| CFS Eco Zone | `CFS_ECOZONE` |
| Layer Stockability | `LAYER_STOCKABILITY` |
| Estimated Site Index | `ESTIMATED_SITE_INDEX` |
| Crown Closure | `CROWN_CLOSURE` |
| Basal Area | `BASAL_AREA_75` |
| Stems per Hectare | `STEMS_PER_HA_75` |
| Species Percent *n* | `SPECIES_PCT_n` |
| Species Code *n* (in a range message) <!-- open-item: OI-024 --> | `SPECIES_PCT_n` |
| Estimated Age *n*, Estimated Age Spp *n* | `EST_AGE_SPPn` |
| Estimated Height *n*, Estimated Height Spp *n* | `EST_HEIGHT_SPPn` |
| Estimated Site Index Spp *n* | `EST_SITE_INDEX_SPPn` |
