# Batch projections

This chapter explains how to run a projection, what each projection status means, and how to follow a projection while it runs. Read it before you run your first projection, or when a projection shows a status you do not expect.

Every projection you run in the web application runs as a batch projection. The application saves the projection, places it in a queue, and runs it in the background. You do not need to keep the projection open while it runs. <!-- open-item: OI-014 -->

## Running a projection

The **Run Projection** button is at the bottom of the projection page. It becomes available when both of these are true:

- The projection has the status **Draft** or **Failed**, or it was cancelled by an administrator (see [Projections cancelled by an administrator](#projections-cancelled-by-an-administrator)).
- Every required section is complete. For Manual Input, that is **Report Details**, **Species Information**, **Site Information**, **Stand Information** and **Report Settings**. For File Upload, that is **Report Details** and **Minimum DBH Limit by Species Group**, and both the polygon file and the layer file must be uploaded.

A section is complete when you select **Next** in it and the application accepts your entries. The progress bar at the top of the page shows each completed section. [Projection inputs](04-projection-inputs.md#input-modes) and [Projection parameters](05-projection-parameters.md#about-parameters) describe the sections.

![A Manual Input projection with every section complete and Run Projection enabled.](images/manual-input-ready-to-run.png)

If a section is not complete, **Run Projection** is not available. Point to the button to see why:

- Manual Input: "Complete and save all required sections above to run projection."
- File Upload: "The projection cannot be run until all sections are complete"

For File Upload, the **Report Settings** section holds **Debug Mode**. It is optional, and it does not affect whether you can run the projection.

![A File Upload projection with every section complete and Run Projection enabled.](images/file-upload-ready-to-run.png)

To run a projection from the projection page:

1. Complete every required section.
2. Select **Run Projection**.

The application saves your settings and submits the projection. It shows the notice **Projection Started** with the message "Projection has been submitted for processing. You can check the status in the Projection List." The status changes to **Queued**, the sections become read only, and the progress display appears at the top of the page (see [Following a running projection](#following-a-running-projection)).

You can also run a **Draft** projection from the projection list:

1. In the row of the projection, open the actions menu.
2. Select **Run**.

**Run** is greyed out until every required section is complete. Point to it to see the message "To run this projection, parameter allocations must total 100%." <!-- open-item: OI-011 --> If the polygon file or the layer file of a File Upload projection is missing, the application shows "Polygon and layer files must be uploaded to run this projection." If the application cannot submit the projection, it shows "Failed to run the projection. Please try again later."

To run several projections at once, see [Working with several projections](03-managing-projections.md#working-with-several-projections).

## Projection statuses

Each projection has a status. The projection list shows it in the **Status** column, and the projection page shows it in the progress display. The list and the projection page update the status automatically, so you do not need to reload the page.

![The My Projections page with projections in Queued, Draft, Failed, Running and Cancelled status.](images/projection-list-statuses.png)

<!-- open-item: OI-052 -->

The table lists every status you can see. The actions are those in the actions menu of the projection list. [Actions for each status](03-managing-projections.md#actions-for-each-status) describes each action.

| Status | What it means | What you can do next |
| --- | --- | --- |
| **Draft** | The projection is saved but is not queued or running. | Complete the sections, then **Run** it. You can also **Edit**, **Duplicate** or **Delete** it. |
| **Queued** | The projection was submitted and is waiting to start. | Wait, or **Cancel** it. You can open it read only. |
| **Running** | The projection is running. | Wait, or **Cancel** it. You can open it read only. |
| **Stuck** | The projection is running but has not reported progress for some time. It returns to **Running** if progress resumes. <!-- open-item: OI-048 --> | Wait, or **Cancel** it. You can open it read only. |
| **Ready** | The projection finished. Its results are ready. | **View** the results, or **Duplicate**, **Download** or **Delete** it. |
| **Failed** | The run stopped before it finished. The progress display shows the stage at which it failed. | **Edit** it, correct the inputs and run it again. You can also **Duplicate**, **Download** or **Delete** it. <!-- open-item: OI-010 --> |
| **Cancelled** (by you) | You cancelled the run on the projection page. This status shows only on that page. The projection list shows the projection as **Draft**. | Change and save a section, or change a file, and the status changes to **Draft**. Then run it again. |
| **Cancelled** (by an administrator) | An administrator cancelled the projection. The progress display shows "Projection Cancelled by Administrator". <!-- open-item: OI-015 --> | **Edit** it and run it again. You can also **Duplicate** or **Delete** it. |

A projection opens read only when its status is **Queued**, **Running**, **Stuck** or **Ready**. It opens for editing when its status is **Draft**, **Failed** or **Cancelled**.

When you save a section of a **Failed** projection, its status changes to **Draft**. When you cancel a **Queued**, **Running** or **Stuck** projection, it returns to **Draft**. [Cancelling a projection](03-managing-projections.md#cancelling-a-projection) describes how to cancel.

## Following a running projection

After you run a projection, the projection page shows a progress display. It stays on the page when the projection is **Queued**, **Running**, **Stuck**, **Ready**, **Failed** or **Cancelled**. For Manual Input, the display is above the tabs. For File Upload, it is above the sections.

The display has four tiles and a progress bar:

| Part | What it shows |
| --- | --- |
| **Status** | The current status of the projection. |
| **Time Elapsed** | The time since the projection started running, in minutes and seconds. Hours and days are added when needed. It shows "-" until the projection starts running. |
| **Polygons Processed** | The number of polygons processed so far, and the total number of polygons, for example 4/9. |
| **Alert Count** | The number of alert messages recorded for the projection. |
| Progress bar | A short description of the stage on the left, and the percentage of polygons processed on the right, for example "44% Complete". |

While a projection waits in the queue, the progress bar shows "Queued for projection..." and "0% Complete". <!-- open-item: OI-050 -->

![The progress of a projection waiting in the queue.](images/run-status-queued.png)

While the projection runs, the progress bar fills in green as polygons are processed. When the details are available, point to the **Polygons Processed** tile to see the number of "Polygons Successfully Projected" and "Polygons Failed to Project". Point to the **Alert Count** tile to see the number of **Errors**, **Warnings** and **Info Messages**, and the number of polygons each one affects. [Progress Log and Alert Log](06-projection-outputs.md#progress-log-and-alert-log) explains the messages.

![The progress of a running projection, with the polygons processed so far.](images/run-status-running.png)

The text on the left of the progress bar depends on the status:

| Status | Progress bar text | Bar colour |
| --- | --- | --- |
| **Queued** | "Queued for projection..." | Green |
| **Running** | "Running Projection Model..." | Green |
| **Stuck** | "Projection Stuck - No Progress Detected..." | Red |
| **Ready** | "Projection Complete", with "Done" on the right | Green, full |
| **Failed** | "Projection Run Failed" | Red |
| **Cancelled** (by you) | "Projection Run Cancelled" | Red |
| **Cancelled** (by an administrator) | "Projection Cancelled by Administrator" | Red |

When a projection fails, a line under the progress bar shows the stage at which it failed: **Processing Inputs**, **Projecting Stands** or **Aggregating Results**. When the application has more detail, the line adds a message after the stage. To try again, edit the projection, correct the inputs and run it again.

![The progress of a projection that failed, with the stage at which it failed.](images/run-status-failed.png)

When a projection finishes, the status changes to **Ready**. For Manual Input, the page opens the **Yield Table** tab, or the **Alert Log** tab if the yield table is empty. [Viewing results](06-projection-outputs.md#viewing-results) describes the results.

## Projections cancelled by an administrator

An administrator can cancel a projection that is queued, running or stuck. When that happens, you see the following:

- The projection list shows the status **Cancelled**.
- On the projection page, the **Status** tile shows **Cancelled**, and the progress bar shows "Projection Cancelled by Administrator" in red.
- When the administrator gave a reason, a **Cancel Reason:** line under the progress bar shows it. <!-- open-item: OI-051 -->

![A projection cancelled by an administrator, with the reason given.](images/run-status-cancelled.png)

You can edit the projection and run it again:

1. In the projection list, open the actions menu of the projection and select **Edit**.
2. Change any section you need to change, and select **Next** in it.
3. Select **Run Projection**.

The status stays **Cancelled** until you run the projection again. You can also **Duplicate** or **Delete** the projection from the actions menu.

## Run times

No source in the application states how long a projection takes to run. <!-- open-item: OI-049 --> While you wait, you see the following:

- A **Queued** projection waits until the system can start it. The **Time Elapsed** tile does not count the time in the queue.
- A **Running** projection shows the time since it started, the polygons processed and the percentage complete.
- You can return to the projection list and do other work. The list updates the status automatically. Open the projection again at any time to see its progress.

**Debug Mode** makes a projection take longer. When you can turn it on, the application shows "Enabling Debug Mode will increase overall projection processing time". [Debug Log](06-projection-outputs.md#debug-log) explains when Debug Mode is available.
