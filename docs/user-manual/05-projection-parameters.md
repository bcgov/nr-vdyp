# Projection parameters

This chapter describes the parameters you set for a projection: the report title and description, the projection type, the age or year range of the yield table, the values the report includes, the minimum diameter reported for each species group, and Debug Mode. Read it when you prepare a projection in either input mode.

## About parameters

Parameters control how a projection runs and what its report includes. They do not describe the stand. The stand is described by the inputs in [Projection inputs](04-projection-inputs.md#input-modes).

Each input mode offers a different set of parameters, and places them on different panels:

| Parameters | Manual Input panel | File Upload panel |
| --- | --- | --- |
| Report title, projection type and description | **Report Details** | **Report Details** |
| Age range | **Report Settings** | **Report Details** |
| Year range and a specific year | Not offered | **Report Details** |
| Values to include in the report | **Report Settings** | **Report Details** |
| Minimum diameter at breast height (DBH) limit for each species group | **Report Settings** | **Minimum DBH Limit by Species Group** |
| Debug Mode | **Report Settings** | **Report Settings** |

The application sets all other parameters itself. You cannot change them.

<!-- open-item: OI-037 -->
<!-- open-item: OI-038 -->
<!-- open-item: OI-014 -->

You complete the panels in the order the application shows them. A panel that is open for changes shows **Editing** in its header.

1. Enter or choose the values in the open panel.
2. Select **Next**. The application checks the values and saves them. The panel closes, and the next panel, if there is one, opens.
3. To discard changes you have not saved, select **Cancel**. **Cancel** is available only after you change a value. When you select it, the **Unsaved Changes** dialog asks you to confirm: "You have unsaved changes that will be lost if you navigate away. Do you wish to continue?" The panel returns to its saved values.
4. To change a panel you have already saved, select **Edit** in its header. The application closes every later panel and marks it as not saved, so you must select **Next** in each of them again.

In the number fields, the arrow buttons and the Up and Down arrow keys change the value by a fixed step: 10 for **Starting Age** and **Finishing Age**, 5 for the age **Increment**, and 1 for the year fields, the year **Increment** and **Include Specific Year**.

You cannot edit a panel while the projection status is **Ready**, **Queued**, **Running** or **Stuck**. The tooltip on **Edit** then says that the section may not be edited with that status. [Viewing and editing a projection](03-managing-projections.md#viewing-and-editing-a-projection) explains when a projection opens for editing.

## Report Details

**Report Details** is the first panel in both input modes. In Manual Input it has three fields:

| Label | Description | Default | Valid values or range | Input modes |
| --- | --- | --- | --- | --- |
| **Report Title (Required)** | The title of the projection and its report. | A Sample Report Title | Any text that is not blank | Both |
| **Projection Type** | The projected values the yield table reports. | **Volume** | **Volume**, **CFS Biomass**, **Both** | Both |
| **Description** | A short description that helps you tell projections apart. Optional. | Blank | Up to 500 characters | Both |

<!-- open-item: OI-032 -->

![The Report Details panel of a Manual Input projection, with a title and description entered.](images/manual-input-report-details.png)

If you leave the title blank, the panel shows "Report Title is required." and does not save. When you select the title field while it still holds the sample title, the application selects the whole title so that you can type over it. The counter under **Description** shows how many of the 500 characters you have used.

The **Projection Type** options report these values:

- **Volume**: projected volumes calculated with B.C. Ministry of Forests methods.
- **CFS Biomass**: projected biomass calculated with Canadian Forest Service (CFS) conversion factors.
- **Both**: both sets of values.

<!-- open-item: OI-037 -->

When you choose **CFS Biomass** or **Both**, the application also changes other parameters:

- It clears **By Species** and makes it unavailable.
- It sets fixed minimum DBH limits for every species group. See [Minimum DBH Limit by Species Group](#minimum-dbh-limit-by-species-group).
- In Manual Input, it makes **Computed MAI** unavailable. <!-- open-item: OI-033 -->

### Age or year range in File Upload

In File Upload, **Report Details** also sets the range of the yield table and the values the report includes.

![The Report Details panel of a File Upload projection, with a title, description and age range entered.](images/file-upload-report-details.png)

Under **Numeric Range Value**, choose **Age** or **Year**. The panel then shows the three range fields for your choice. The fields do not say "(Required)", but you must fill in all three before you select **Next**.

| Label | Description | Default | Valid values or range | Input modes |
| --- | --- | --- | --- | --- |
| **Numeric Range Value** | Whether the yield table range is set by stand age or by calendar year. | **Age** | **Age**, **Year** | File Upload |
| **Starting Age** | The first age in the yield table. | Blank | 0 to 600 | File Upload |
| **Finishing Age** | The last age in the yield table. | Blank | 1 to 1200, and not less than **Starting Age** | File Upload |
| **Increment** (age) | The number of years between rows of the yield table. | Blank | 1 to 350 | File Upload |
| **Starting Year** | The first calendar year in the yield table. | Blank | 1400 to 3250 | File Upload |
| **Finishing Year** | The last calendar year in the yield table. | Blank | 1400 to 3250, and not earlier than **Starting Year** | File Upload |
| **Increment** (year) | The number of years between rows of the yield table. | Blank | 1 to 350 | File Upload |
| **Include Specific Year** | A calendar year that the yield table must include. Optional. | Blank | 1400 to 2500 | File Upload |

<!-- open-item: OI-030 -->
<!-- open-item: OI-031 -->

All range fields accept whole numbers only. The arrow buttons next to each field keep the value within its range. A value you type is checked when you select **Next**.

### Age and year range messages

When a range value is missing or not valid, the panel shows a message under the field and does not save. The age messages also appear in the Manual Input **Report Settings** panel. If **Finishing Age** or **Finishing Year** is both out of range and less than the starting value, the panel shows only the message about the starting value.

| Problem | Message |
| --- | --- |
| **Starting Age** is blank | "Starting Age is required." |
| **Finishing Age** is blank | "Finishing Age is required." |
| An **Increment** is blank | "Increment is required." |
| **Starting Year** is blank | "Start Year is required." |
| **Finishing Year** is blank | "End Year is required." |
| **Starting Age** is out of range | "'Starting Age' must range from 0 and 600" |
| **Finishing Age** is out of range | "'Finishing Age' must range from 1 and 1200" |
| An **Increment** is out of range | "'Increment' must range from 1 and 350" |
| **Starting Year** is out of range | "'Start Year' must range from 1400 and 3250" |
| **Finishing Year** is out of range | "'End Year' must range from 1400 and 3250" |
| **Finishing Age** is less than **Starting Age** | "'Finish Age' must be at least as great as the 'Start Age'" |
| **Finishing Year** is earlier than **Starting Year** | "'End Year' must be at least as great as the 'Start Year'" |

<!-- open-item: OI-036 -->

For example, a **Finishing Age** of 100 with a **Starting Age** of 200 shows the message under **Finishing Age**:

![The Report Details panel showing the message for a finishing age earlier than the starting age.](images/validation-age-range.png)

### Values to include in the report in File Upload

Under **Include the following values in the Report**, select each value you want the File Upload report to include. [Yield Table](06-projection-outputs.md#yield-table) describes the columns these values add.

| Label | Description | Default | Valid values or range | Input modes |
| --- | --- | --- | --- | --- |
| **Forward** | Projects the stand forward in time from its reference year. | Selected | Selected or cleared | File Upload |
| **Backward** | Projects the stand backward in time. | Cleared | Selected or cleared | File Upload |
| **By Species** | Shows projected values for each species. Unavailable when **Projection Type** is **CFS Biomass** or **Both**. | Cleared | Selected or cleared | File Upload |
| **Secondary Species Height** | Shows the dominant height of the secondary species of each layer. | Cleared | Selected or cleared | File Upload |
| **Projection Mode** | Adds a column that shows how each row was projected. | Cleared | Selected or cleared | File Upload |
| **Polygon ID** | Adds the polygon identifier to the yield table. | Cleared | Selected or cleared | File Upload |
| **Current Year** | Makes the yield table include the current year. | Cleared | Selected or cleared | File Upload |
| **Reference Year** | Makes the yield table include the reference year of each polygon. | Cleared | Selected or cleared | File Upload |

<!-- open-item: OI-035 -->

## Minimum DBH Limit by Species Group

The minimum DBH limit sets, for each species group, the smallest diameter class that the reported values include. A limit of 12.5 cm+, for example, reports trees of 12.5 cm DBH and larger. Each species group has a slider with five limits:

- **4.0 cm+**
- **7.5 cm+**
- **12.5 cm+**
- **17.5 cm+**
- **22.5 cm+**

The two input modes place the sliders differently:

- **File Upload**: a panel of its own, **Minimum DBH Limit by Species Group**, after **Report Details**. It lists all 16 species groups: AC, AT, B, C, D, E, F, H, L, MB, PA, PL, PW, PY, S and Y. If you change the **Projection Type** in **Report Details**, the application sets every limit back to the default for the new type, and the limits you changed are lost.
- **Manual Input**: a section of the **Report Settings** panel. It lists only the species groups of the species you entered in **Species Information**, in alphabetical order, and leaves out species with a blank or 0 percentage. If you change the species list, the application sets every limit back to the default for the **Projection Type**, and the limits you changed are lost.

On a narrow screen, the panel or section title reads **Min DBH by Species Group (cm+)**, and the slider labels leave out "cm+".

![The Minimum DBH Limit by Species Group panel with its default limits.](images/file-upload-minimum-dbh.png)

The defaults depend on the **Projection Type**:

| Projection Type | Limit for each species group | Can you change it? |
| --- | --- | --- |
| **Volume** | **7.5 cm+** for every group | Yes |
| **CFS Biomass** or **Both** | **12.5 cm+** for AC, AT, D, E, L, MB, PA, PL, PW and PY; **17.5 cm+** for B, C, F, H, S and Y | No |

<!-- open-item: OI-034 -->
<!-- open-item: OI-037 -->

To change a limit:

1. Move the slider of the species group to the limit you want.
2. Select **Next**. In File Upload, the application saves the limits and opens the **File Upload** panel. In Manual Input, the limits are saved with the rest of **Report Settings**.

## Report Settings

**Report Settings** is the last panel in both input modes. Its contents differ between the two modes.

### Report Settings in Manual Input

In Manual Input, **Report Settings** sets the age range of the yield table, the values the report includes, the minimum DBH limits and Debug Mode. Manual Input offers an age range only, not a year range.

![The Report Settings panel of a Manual Input projection, with an age range entered.](images/manual-input-report-settings.png)

| Label | Description | Default | Valid values or range | Input modes |
| --- | --- | --- | --- | --- |
| **Starting Age (Required)** | The first age in the yield table. | Blank | 0 to 600 | Manual Input |
| **Finishing Age (Required)** | The last age in the yield table. | Blank | 1 to 1200, and not less than **Starting Age** | Manual Input |
| **Increment (Required)** | The number of years between rows of the yield table. | Blank | 1 to 350 | Manual Input |

<!-- open-item: OI-030 -->

The age fields accept whole numbers only. When a value is missing or not valid, the panel shows one of the messages in [Age and year range messages](#age-and-year-range-messages).

Under **Include the following values in the Report**, select each value you want the report to include. Some values are available only in certain conditions; an unavailable value is shown greyed out.

| Label | Description | Default | Valid values or range | Input modes |
| --- | --- | --- | --- | --- |
| **Forward** | Projects the stand forward in time from its reference year. | Selected | Selected or cleared | Manual Input |
| **Backward** | Projects the stand backward in time. | Cleared | Selected or cleared | Manual Input |
| **Computed MAI** | Adds mean annual increment (MAI) values to the report. Unavailable when **Projection Type** is **CFS Biomass** or **Both**. | Cleared | Selected or cleared | Manual Input |
| **Culmination Values** | Adds the culmination values, the ages at which mean annual increment is greatest, to the report. Available only when **Starting Age** is 10 or less and **Finishing Age** is 300 or more. | Cleared | Selected or cleared | Manual Input |
| **By Species** | Shows projected values for each species. Unavailable when **Projection Type** is **CFS Biomass** or **Both**. | Cleared | Selected or cleared | Manual Input |
| **Secondary Species Height** | Shows the dominant height of the secondary species. Unavailable when **Species % Derived By:** in **Species Information** is **Volume**. | Cleared | Selected or cleared | Manual Input |

<!-- open-item: OI-033 -->
<!-- open-item: OI-035 -->

If you change the ages so that **Culmination Values** is no longer available, the application clears it. In the same way, choosing **Volume** for **Species % Derived By:** clears **Secondary Species Height**.

Below these values, the panel shows the minimum DBH limits for the species groups of the stand. See [Minimum DBH Limit by Species Group](#minimum-dbh-limit-by-species-group).

Last, the panel offers **Debug Mode**:

| Label | Description | Default | Valid values or range | Input modes |
| --- | --- | --- | --- | --- |
| **Debug Mode** | Writes a detailed Debug Log for the projection. | **Off** | **On**, **Off** | Both |

<!-- open-item: OI-037 -->

Under the control, the panel shows "Enabling Debug Mode will increase overall projection processing time". [Debug Log](06-projection-outputs.md#debug-log) describes the log that Debug Mode writes.

Select **Next** to check and save the panel. When every panel is complete, you can run the projection, as described in [Running a projection](07-batch-projections.md#running-a-projection).

### Report Settings in File Upload

In File Upload, **Report Settings** comes after the **File Upload** panel and holds only **Debug Mode**. Its default is **Off**.

- **Debug Mode** is unavailable until you upload a polygon file in the **File Upload** panel.
- Under the control, the panel shows "Enabling Debug Mode will increase overall projection processing time".
- If the polygon file has more polygons than Debug Mode allows, **Debug Mode** stays unavailable and the panel shows "Debug Mode is only available for single-polygon file uploads." instead.
- If you replace or remove the polygon file, and the new file does not allow Debug Mode, the application switches **Debug Mode** to **Off**. If Debug Mode was **On**, the header of the closed **File Upload** panel then shows "Debug Mode is disabled because your file contains multiple polygons."
- The application saves your choice as soon as you change it. The panel has no **Next** button.

[Debug Log](06-projection-outputs.md#debug-log) explains the polygon limit for Debug Mode and the log it writes.
