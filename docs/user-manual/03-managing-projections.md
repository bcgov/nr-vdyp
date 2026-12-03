# Managing projections

This chapter explains how to find, create, open, duplicate, cancel and delete your projections from the **My Projections** page. Read it before you create your first projection, and return to it when you need to manage several projections at once.

## The projection list

The **My Projections** page lists every projection you own. It opens when you sign in, and you can return to it from any projection by selecting **Return to my Projections List**.

![The My Projections page listing projections in Draft and Ready status.](images/projection-list.png)

The list shows these columns:

| Column | What it shows |
| --- | --- |
| **Projection Title** | The title you gave the projection. |
| **Description** | The description you gave the projection. |
| **Method** | The input mode: **Manual Input** or **File Upload**. |
| **Projection Type** | The volumes the projection reports: **Volume**, **CFS Biomass** or **Both**. It is blank when the projection reports neither. |
| **Last Updated** | The month, day and time of the last change to the projection, for example "Nov 20 / 10:40". Times use the time zone of your browser and the 24-hour clock. |
| **Expiration** | The month and day the projection expires. See [Expiration](#expiration). |
| **Status** | The projection status, for example **Draft** or **Ready**. See [Projection statuses](07-batch-projections.md#projection-statuses). |

<!-- open-item: OI-014 -->

The button with three vertical dots at the end of each row opens the actions menu for that projection. See [Actions for each status](#actions-for-each-status).

The list updates itself while it is open, so a status change appears without reloading the page.

### Sorting the list

The list first shows the most recently updated projection at the top. To sort by another column, select its heading. An arrow beside the heading shows the sort direction. Select the same heading again to reverse the order.

### Moving between pages

The list shows 20 projections on each page. Below the list:

- "Showing 1 to 5 of 5" tells you which projections the page shows, out of the total.
- The arrows and page numbers move between pages.
- **Show** and **entries** let you choose how many projections each page shows: 10, 20, 50 or 100.

When you have no projections, the list shows "No projections found. Create a new projection to build your history." and "No records to display".

<!-- open-item: OI-013 -->

### The card view on narrow screens

When the browser window is 1025 pixels wide or narrower, the list shows each projection as a card instead of a table row. Each card shows the title, the status, **Last Updated**, **Method**, **Range Type**, **Expiration** and **Description**. The actions for the projection appear as buttons at the bottom of the card.

<!-- open-item: OI-012 -->

In the card view, choose the order from the **Sort By:** list. The options sort by projection title, last update, method or status, in either direction. The card view does not offer the check boxes or the bulk actions described in [Working with several projections](#working-with-several-projections). On a very narrow screen, the **New Projection** button reads **Projection**.

## Creating a projection

You can describe the stands to project in one of two input modes:

- **Manual Input**: you enter one stand in a series of panels on screen.
- **File Upload**: you upload a polygon file and a layer file that describe one or more polygons.

[Input modes](04-projection-inputs.md#input-modes) explains which mode to choose.

To create a projection:

1. On the **My Projections** page, select **New Projection**.
2. Select **Manual Input** or **File Upload**.

![The New Projection menu, offering Manual Input and File Upload.](images/new-projection-menu.png)

The projection page opens. Its heading shows the input mode, followed by the projection title once you enter one, for example "Manual Input: Pine Spruce Stand".

The application saves the new projection when you confirm its first panel. From then on, the projection appears in your list with the status **Draft**, and the application saves each panel you confirm.

For the inputs each mode needs, see [Projection inputs](04-projection-inputs.md#manual-input). For the parameters, see [Projection parameters](05-projection-parameters.md#about-parameters).

## Actions for each status

The actions menu offers only the actions that the status of the projection allows. The table lists them. A projection that an administrator cancelled shows the status **Cancelled**.

<!-- open-item: OI-015 -->

| Status | Run | Edit | View | Duplicate | Download | Cancel | Delete |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **Draft** | Yes | Yes | No | Yes | No | No | Yes |
| **Queued** | No | No | No | No | No | Yes | No |
| **Running** | No | No | No | No | No | Yes | No |
| **Stuck** | No | No | No | No | No | Yes | No |
| **Ready** | No | No | Yes | Yes | Yes | No | Yes |
| **Failed** | No | Yes | No | Yes | Yes | No | Yes |
| **Cancelled** | No | Yes | No | Yes | No | No | Yes |

<!-- open-item: OI-007 -->
<!-- open-item: OI-008 -->
<!-- open-item: OI-009 -->
<!-- open-item: OI-010 -->

For what each status means, see [Projection statuses](07-batch-projections.md#projection-statuses). For a projection cancelled by an administrator, see [Projections cancelled by an administrator](07-batch-projections.md#projections-cancelled-by-an-administrator).

**Run** appears for every **Draft** projection, but you can select it only when the projection is complete: it has a title, its required inputs and parameters are saved and, for File Upload, both files are uploaded. Until then, **Run** is greyed out.

<!-- open-item: OI-011 -->

![The Actions menu of a Draft projection, offering Run, Edit, Duplicate and Delete.](images/actions-menu-draft.png)

When you select **Run**, the application sends the projection for processing and shows "Projection has been submitted for processing. You can check the status in the Projection List." [Running a projection](07-batch-projections.md#running-a-projection) explains what happens next.

A **Ready** projection has results. Its menu offers **View** and **Download** in place of **Run** and **Edit**.

![The Actions menu of a Ready projection, offering View, Duplicate, Download and Delete.](images/actions-menu-ready.png)

While a projection is **Queued**, **Running** or **Stuck**, its menu offers only **Cancel**.

![The Actions menu of a Running projection, offering Cancel only.](images/actions-menu-running.png)


**Download** saves the results of the projection as a ZIP file. [Printing and downloading](06-projection-outputs.md#printing-and-downloading) describes the files it contains.

## Viewing and editing a projection

To open a projection, select its row in the list, or its card in the card view. You can also select **View** or **Edit** in the actions menu.

The status decides how the projection opens:

| Status | Opens |
| --- | --- |
| **Draft**, **Failed**, **Cancelled** | For editing. You can change the inputs and parameters and run the projection. |
| **Ready**, **Queued**, **Running**, **Stuck** | Read only. You can look at the inputs and parameters but not change them. |

A **Ready** projection also shows its results. See [Viewing results](06-projection-outputs.md#viewing-results).

If the status of a projection changed after the list last updated, the application opens it read only when the new status requires it. It then shows "This projection is read-only and cannot be edited." or "This projection is read-only in its current status and has been opened in view-only mode."

When you save a change to a **Failed** projection, its status changes to **Draft**, and you can run it again.

If you try to leave a projection that has changes you have not confirmed, the application asks "You have unsaved changes that will be lost if you navigate away. Do you wish to continue?" Select **Continue** to leave without saving, or **Cancel** to stay.

To return to the list, select **Return to my Projections List** above the projection heading.

## Duplicating a projection

**Duplicate** creates a new projection from an existing one, so you can change and run it without changing the original. You can duplicate a projection whose status is **Draft**, **Ready**, **Failed** or **Cancelled**.

To duplicate a projection:

1. In the list, open the actions menu of the projection.
2. Select **Duplicate**.
3. In the confirmation, select **Continue**.

![The confirmation shown before a projection is duplicated.](images/duplicate-confirmation.png)

The application confirms that the projection "has been successfully duplicated" and adds the duplicate to your list.

The duplicate:

- has the title of the original followed by " - COPY". If you already have a duplicate of the same projection, the application adds a number, for example " - COPY2";
- has the status **Draft**;
- has the description and the parameters of the original, except **Debug Mode**, which is always Off;
- for Manual Input, has the stand information of the original;
- for File Upload, has a copy of the polygon file and the layer file of the original;
- has no results, Progress Log or Alert Log.

When you open the duplicate, a note below its panels names the original and the date and time of duplication, for example "*This Projection was duplicated from Pine Spruce Stand on Nov 20 at 10:25."

## Cancelling a projection

You can cancel a projection while its status is **Queued**, **Running** or **Stuck**. Cancelling stops the run.

To cancel a projection:

1. In the list, open the actions menu of the projection.
2. Select **Cancel**.
3. In the confirmation, select **Continue**.

![The confirmation shown before a running projection is cancelled.](images/cancel-confirmation.png)

The application shows "Projection has been successfully cancelled." The projection returns to the status **Draft**, so you can edit it and run it again. You can also cancel an open projection with the **Cancel** button on the projection page. See [Following a running projection](07-batch-projections.md#following-a-running-projection).

If the projection finished before the cancellation reached it, the application does not cancel it and shows one of these messages instead:

| Message | Meaning |
| --- | --- |
| "Cannot cancel the projection run. Projection has already completed. Results are ready." | The projection is now **Ready**. |
| "Projection has already finished with errors." | The projection is now **Failed**. |
| "Projection is no longer running." | The projection has another status that cannot be cancelled. |

## Deleting a projection

You can delete a projection whose status is **Draft**, **Ready**, **Failed** or **Cancelled**. You cannot delete a projection while it is **Queued**, **Running** or **Stuck**; cancel it first.

Deleting removes the projection, its input files and its results. You cannot undo it.

To delete a projection:

1. In the list, open the actions menu of the projection.
2. Select **Delete**.
3. Read the confirmation. It warns that the projection "will not be recoverable and will be removed forever".
4. Select **Continue** to delete the projection, or **Cancel** to keep it.

![The confirmation shown before a projection is deleted.](images/delete-confirmation.png)

The application shows "Projection has been successfully deleted." and removes the projection from the list. If you want to keep the results, download them before you delete the projection.

## Working with several projections

In the table view, you can select several projections and apply one action to all of them.

To select projections, select the check box at the start of each row. To select every projection on the current page, select the check box in the heading row. Select it again to clear the selection.

When you select at least one projection, the bulk action bar appears above the list. It shows how many projections you selected, for example **2 Selected**, and offers **Run**, **Download**, **Duplicate**, **Cancel** and **Delete**. An action is greyed out when it does not apply to your selection. To clear the selection, select the **X** at the left of the bar.

![Two selected projections and the bulk action bar with Run, Download, Duplicate, Cancel and Delete.](images/bulk-action-bar.png)

| Action | Available when | What happens |
| --- | --- | --- |
| **Run** | Every selected projection is **Draft** and complete. | Asks you to confirm, then runs each projection. |
| **Download** | At least one selected projection is **Ready** or **Failed**. | Downloads each of those projections as a separate ZIP file. If your selection includes other projections, it first warns that "Only projections with a Status of Ready or Failed will download." |
| **Duplicate** | No selected projection is **Queued**, **Running** or **Stuck**. | Asks you to confirm, then duplicates each projection. |
| **Cancel** | Every selected projection is **Queued**, **Running** or **Stuck**. | Asks you to confirm, then cancels each projection that is still running. |
| **Delete** | At least one selected projection is not **Queued**, **Running** or **Stuck**. | Asks you to confirm, then deletes each projection that is not **Queued**, **Running** or **Stuck**. |

<!-- open-item: OI-010 -->

Before it deletes the selected projections, the application asks you to confirm. Select **Continue** to delete them, or **Cancel** to keep them. You cannot undo the deletion.

![The confirmation shown before the selected projections are deleted.](images/bulk-delete-confirmation.png)

After a bulk action, the application reports how many projections it changed, for example "2 projection(s) deleted successfully." It also reports projections it skipped, for example "1 running or queued projection(s) were skipped and could not be deleted." or "1 projection(s) were not running and could not be cancelled."

## Expiration

Each projection expires 30 days after its last update. The **Expiration** column shows the month and day it expires.

Any change to a projection moves its expiration date, because it changes the **Last Updated** date. Saving a panel, running the projection and a change of status are all changes. Opening, viewing or downloading a projection does not change it.

Once a day, the application deletes the projections whose expiration date has passed, with their input files and results. You cannot recover an expired projection, so download any results you need before the expiration date. A projection that is **Queued**, **Running** or **Stuck** is not deleted while it has that status.
