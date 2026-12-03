# Troubleshooting and FAQ

This chapter helps you when something does not work as you expect. It lists the messages and statuses you can meet, explains what causes them, and says what to do next.

## Problems and solutions

The application shows messages in three places:

- Below a field or a file area, in red, while you enter values or attach files.
- In a notification with a title, which closes by itself after 5 seconds. You can also close it with its close button.
- In the progress display of a projection that you have run.

Each section below starts with the message or status you see.

### My file upload is rejected

When you attach a polygon file or a layer file, the application first checks the file in your browser. If the check fails, it shows one of these messages below the file area, and does not attach the file.

| Message | Cause | What to do |
| --- | --- | --- |
| "The Polygon file is empty. Please upload a file with data." or "The Layer file is empty. Please upload a file with data." | The first line of the file is empty. | Attach a file whose first line is the header row. |
| "The Polygon file contains duplicate column names. Each column must have a unique name. Please fix the file and try again." (or the same message for the Layer file), followed by "Duplicate columns found:" and the column names | The header row names the same column more than once. Capital and small letters are treated as the same. | Remove or rename the repeated column. |
| "The Polygon file has an incorrect number of columns. Expected 43 columns." | The first value in the file is not `FEATURE_ID`, so the application reads the first row as data, and that row does not have 43 values. | Add the header row, or correct the number of columns. |
| "The Layer file has an incorrect number of columns. Expected between 38 and 51 columns." | The first value in the file is not `FEATURE_ID`, and the first row does not have between 38 and 51 values. | Add the header row, or correct the number of columns. |
| "A Layer file was uploaded to the Polygon file area. Please upload a Polygon file." | The header row does not match the polygon file, and its second column is the second column of a layer file. | Attach the layer file in the layer file area, and the polygon file in the polygon file area. |
| "A Polygon file was uploaded to the Layer file area. Please upload a Layer file." | The header row does not match the layer file, and its second column is the second column of a polygon file. | Attach each file in its own area. |
| A message that lists "Missing columns:", "Extra columns:" or "Mismatches:" and ends with "Please ensure the headers match the required order." | The header row starts with `FEATURE_ID`, but some column names are missing, are not expected, or are in the wrong place. A mismatch reads, for example, "Position 3: Expected 'POLYGON_NUMBER', found 'MAP_ID'". The message names at most two columns of each kind, then the number of others. | Correct the header row so that it has the expected columns in the expected order. |

The columns each file must have, in order, are in [Polygon file](04-projection-inputs.md#polygon-file) and [Layer file](04-projection-inputs.md#layer-file).

If the file passes the check in your browser, the application sends it and checks it again. If that check fails, you see the notification **File Upload Failed** with the message "Failed to upload the file. Please try again." The code confirms these causes:

- The file name does not end in `.csv`.
- The file name is longer than 255 characters, or contains `/`, `\`, `:` or `..`.
- The file name has a second extension that belongs to another file type, for example `.xlsx.csv` or `.zip.csv`.
- Your browser does not identify the file as comma-separated values (CSV).
- The file is empty, or is larger than the size limit. <!-- open-item: OI-017 -->
- The file is not a text file, for example a ZIP, PDF, image or program file renamed to `.csv`.
- The file has no header row, or its header row does not exactly match the expected columns. <!-- open-item: OI-018 -->

To fix the problem, save the file as CSV, keep the header row, and check the file name and the columns against [File Upload](04-projection-inputs.md#file-upload). Then attach it again.

If you were replacing a file that was already attached, the application removes the earlier file before it sends the new one. If the new file is rejected, attach a correct file again before you run the projection. <!-- open-item: OI-053 -->

### I cannot run my projection

**Run Projection** on the projection page is greyed out until the projection can run. Point to it to see why:

| Message | Cause | What to do |
| --- | --- | --- |
| "Complete and save all required sections above to run projection." | Manual Input: a required section is not complete and saved. | Complete each section and select **Next** in each one. |
| "The projection cannot be run until all sections are complete" | File Upload: a section is not complete, or a file is not attached. | Complete each section and attach both files. |
| "This projection may not be run with a status of Ready" | The projection is **Queued**, **Running**, **Stuck** or **Ready**. The message names the status. | Wait for the run to finish, or **Duplicate** a **Ready** projection and run the copy. |

In the projection list, **Run** is greyed out for a **Draft** projection that is not complete. Point to it to see "To run this projection, parameter allocations must total 100%." The application shows this message whenever a required section is incomplete or a file is missing, not only when percentages do not add up. <!-- open-item: OI-011 --> Open the projection with **Edit** to see which section is incomplete.

When you select **Run** or **Run Projection**, you can see these messages:

| Message | Cause | What to do |
| --- | --- | --- |
| "Polygon and layer files must be uploaded to run this projection." (title **Projection Run Failed**) | You ran a File Upload projection from the list, and a file is missing. | Edit the projection and attach both files. |
| "Polygon file is missing. Please upload the required file." or "Layer file is missing. Please upload the required file." | You ran a File Upload projection from its page, and that file is missing. | Attach the file. |
| "Failed to run the projection. Please try again later." (title **Projection Run Failed**) | You ran the projection from the list, and it could not be loaded, is no longer a **Draft**, or could not be submitted. | Check the status in the list, open the projection and run it again. |
| A message that starts "Failed to run the projection due to", for example "Failed to run the projection due to the server not understanding the request. Please try again later." (title **Bad Request**) | You ran the projection from its page, and the application refused or could not complete the request. | See below. |

<!-- open-item: OI-055 -->

The application refuses a run with the **Bad Request** message when no polygon file or layer file is saved with the projection, when the saved parameters are not valid, or when the projection's status does not allow a run. Return to the list, check the status, open the projection and check each section and file.

Other titles mean that the application could not reach the service or the service could not answer. The rest of the message names the reason:

| Title | Message after "Failed to run the projection due to" |
| --- | --- |
| **Communication Error** | "service communication error. Please try again later. (Error: No Response)" |
| **Timeout Error** | "request timed out. Please try again later." |
| **Gateway Timeout** | "the server not responding in time. Please try again later." |
| **Bad Gateway** | "the server being unable to complete the request. Please try again later." |
| **Service Unavailable** | "the service being unavailable. Please try again later." |
| **Internal Server Error** | "internal server error. Please try again later." |
| **Not Found** | "the requested resource not being found. Please try again later." |
| **Unauthorized** | "the requirement to log in to access the resource. Please try again later." |

For these, wait a few minutes and run the projection again. For **Unauthorized**, sign out and sign in again first. If the message comes back, see [Getting help](#getting-help).

### My projection failed

The status is **Failed**. The progress display shows "Projection Run Failed" and, below the progress bar, the stage at which the run stopped, followed by a description of the error when one is available. <!-- open-item: OI-054 --> The stage is one of these:

| Stage | Where the run stopped |
| --- | --- |
| **Processing Inputs** | While reading and preparing the polygon and layer files. |
| **Projecting Stands** | While projecting the polygons. |
| **Aggregating Results** | While combining and saving the results. |

To run the projection again:

1. In the projection list, open the actions menu of the projection and select **Edit**.
2. Correct the inputs. For **Processing Inputs**, check the files against [Projection inputs](04-projection-inputs.md#file-upload).
3. Select **Next** in a section to save it. The status changes to **Draft**.
4. Select **Run Projection**.

<!-- open-item: OI-010 -->

The status table in [Projection statuses](07-batch-projections.md#projection-statuses) lists what you can do with a **Failed** projection.

### My projection finished, but some polygons have no results

A polygon can fail to project while the projection as a whole succeeds. The status is then **Ready**, not **Failed**.

1. Open the projection.
2. Point to **Polygons Processed**. While the projection is **Running** or **Ready**, it shows "Polygons Successfully Projected" and "Polygons Failed to Project" with a count for each.
3. Point to **Alert Count** to see the number of "Errors", "Warnings" and "Info Messages", each with the number of polygons it affects. <!-- open-item: OI-042 -->
4. Read the **Alert Log** to find the polygons and the reason for each message.

[Progress Log and Alert Log](06-projection-outputs.md#progress-log-and-alert-log) explains how to read the **Alert Log**. [Common validation messages](04-projection-inputs.md#common-validation-messages) explains the messages you meet most often and how to fix the input.

### My projection is stuck

The status is **Stuck**. The progress display shows "Projection Stuck - No Progress Detected...".

A projection becomes **Stuck** when it is running but has not reported progress for a set time. <!-- open-item: OI-048 --> If progress resumes, the status returns to **Running** by itself. A **Stuck** projection opens read only.

You can wait, or cancel the projection and run it again:

1. On the projection page, select **Cancel** or **Cancel Run**. In the projection list, select **Cancel** in the actions menu of the projection, then confirm.
2. Wait for the notification **Projection Cancelled**. The projection returns to **Draft**.
3. Run the projection again.

[Cancelling a projection](03-managing-projections.md#cancelling-a-projection) describes the cancellation in detail.

### My projection was cancelled

How you see a cancelled projection depends on who cancelled it.

If you cancelled it, the notification **Projection Cancelled** shows "Projection has been successfully cancelled." The projection page shows the status **Cancelled** and "Projection Run Cancelled". The projection list shows the projection as **Draft**. When you change a section or a file, the page also shows **Draft**. You can run the projection again.

If an administrator cancelled it, the projection list shows the status **Cancelled**. The progress display shows "Projection Cancelled by Administrator". When the administrator gave a reason, a **Cancel Reason:** line shows it. You can edit the projection and run it again. [Projections cancelled by an administrator](07-batch-projections.md#projections-cancelled-by-an-administrator) describes this case.

When you try to cancel a projection that is no longer running, you see one of these notifications instead:

| Title | Message | Meaning |
| --- | --- | --- |
| **Projection Completed** | "Cannot cancel the projection run. Projection has already completed. Results are ready." | The run finished before your request. |
| **Projection Failed** | "Projection has already finished with errors." | The run failed before your request. See [My projection failed](#my-projection-failed). |
| **Cannot Cancel** | "Projection is no longer running." | The projection is no longer **Queued**, **Running** or **Stuck**. |
| **Projection Cancel Failed** | "Failed to cancel the projection. Please try again later." | The request did not succeed. Try again. |

### My projection is no longer in the list

The application deletes a projection when it expires. A projection expires 30 days after its last update. The **Expiration** column shows the date. An expired projection, its files and its results cannot be recovered. [Expiration](03-managing-projections.md#expiration) explains which changes move the expiration date.

A projection you deleted yourself cannot be recovered either. See [Deleting a projection](03-managing-projections.md#deleting-a-projection).

If neither applies, check the other pages of the list, and the sort order. See [The projection list](03-managing-projections.md#the-projection-list).

### My projection opens read only

A projection opens read only when its status is **Queued**, **Running**, **Stuck** or **Ready**. You can see these messages:

- If you select **Edit** for such a projection, the notification **Read-only projection** shows "This projection is read-only and cannot be edited." The projection opens read only.
- If you reload the projection page and the status no longer allows editing, the notification **View Only** shows "This projection is read-only in its current status and has been opened in view-only mode."
- If you point to the edit button of a section, you see, for example, "This section may not be edited with a status of Ready".

To change a **Ready** projection, select **Duplicate** in the actions menu and change the copy. See [Duplicating a projection](03-managing-projections.md#duplicating-a-projection).

### I see "No Projection Selected"

The notification **No Projection Selected** shows "No projection was selected. Please select a projection from the list." The application then returns you to the projection list.

The application remembers the open projection only in the browser tab where you opened it. You see this message when you open the projection page address in another way, for example in a new browser tab or from a bookmark. Open the projection from the projection list instead.

### My projection or its results do not load

| Title | Message | What to do |
| --- | --- | --- |
| **Projection Load Failed** | "Failed to load the projection. Please try again later." | Return to the list and open the projection again. If the projection is no longer in the list, see [My projection is no longer in the list](#my-projection-is-no-longer-in-the-list). |
| **Results Load Failed** | "Failed to load projection results. Please try downloading the report instead." | Download the results. See [Printing and downloading](06-projection-outputs.md#printing-and-downloading). |
| **Download Failed** | A message that ends "was unable to download to your device. Please try your download again." | Download again. |
| **Warning** | "One or more of your selections does not contain any files to download. Only projections with a Status of Ready or Failed will download." | Select only projections whose status is **Ready** or **Failed**. |

### I am signed out, or see an authentication message

The application checks your sign-in while you work. If the check fails, it shows a message such as "Error during User authentication verification (Error: AUTH_001). Please log in again." and signs you out. The error code at the end can differ. Sign in again as described in [Signing in](02-getting-started.md#signing-in).

If you see "Your session is not active. Please log out and try logging in again.", sign out from the user menu and sign in again.

If you see the page **VDYP Unauthorized Page** with "An authorization error has occurred." and "Required role does not exist.", the application refused access for your account. See [Getting help](#getting-help).

If you see "The page you are looking for cannot be found.", the page address is not one the application knows. Return to the projection list.

## Frequently asked questions

**How long does the application keep my projections?**
Thirty days after their last update. See [Expiration](03-managing-projections.md#expiration).

**Do I need to keep the projection open while it runs?**
No. The projection runs in the background. Its status in the projection list changes when it finishes. See [Running a projection](07-batch-projections.md#running-a-projection).

**How long does a projection take to run?**
The application does not state run times. See [Run times](07-batch-projections.md#run-times).

**Why does my cancelled projection show Draft in the list?**
When you cancel a projection, it returns to **Draft**. Only the projection page shows **Cancelled**, until you change a section or a file. See [My projection was cancelled](#my-projection-was-cancelled).

**Why can I not change a Ready projection?**
A **Ready** projection is read only. **Duplicate** it and change the copy. See [Duplicating a projection](03-managing-projections.md#duplicating-a-projection).

**Why can I not turn on Debug Mode?**
Debug Mode is available only for a polygon file with a single polygon. The application shows "Debug Mode is only available for single-polygon file uploads." If you attach a file with more polygons while Debug Mode is on, it shows "Debug Mode is disabled because your file contains multiple polygons." and turns Debug Mode off. See [Debug Log](06-projection-outputs.md#debug-log).

**Why is the Debug Log empty?**
The **Debug Log** shows "No debug log was produced for this projection." when the run did not produce one, for example when Debug Mode was off. See [Debug Log](06-projection-outputs.md#debug-log).

**What does the "Unsaved Changes" message mean?**
You changed a section and did not save it with **Next**, then tried to leave the page. The message reads "You have unsaved changes that will be lost if you navigate away. Do you wish to continue?" Select **Cancel** to stay and save your changes, or **Continue** to leave without saving them.

**Which file format does File Upload accept?**
Two CSV files, a polygon file and a layer file, each with a header row. See [File Upload](04-projection-inputs.md#file-upload).

**Which version of the application am I using?**
The bottom of each page shows "VDYP Version:" followed by the version number.

## Getting help

The header shows **Training and Support** (**Support** on narrow screens). <!-- open-item: OI-006 -->

The footer shows "We can help in over 220 languages and through other accessible options." with the links **Call, email or text us** and **find a service centre**, and a **Contact us** link under **MORE INFO**. These links lead to general Government of British Columbia help pages, not to a VDYP support team.

When you ask for help with a problem, include:

- the version number shown at the bottom of the page;
- the title and status of the projection;
- the exact message you saw, including its title and any error code;
- the stage shown for a **Failed** projection.

<!-- open-item: OI-014 -->
