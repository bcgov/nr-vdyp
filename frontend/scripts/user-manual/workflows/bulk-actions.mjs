// Workflow: selecting several projections and the bulk action bar.
//
// The bulk Delete dialog is dismissed with Cancel, so no projection changes.
import { SAMPLE } from '../seed-data.mjs'
import {
  confirmationDialog,
  dismissDialog,
  selectRows,
  waitForRow,
} from '../ui.mjs'

export default async ({ page, capture }) => {
  await waitForRow(page, SAMPLE.DRAFT_UPLOAD)
  await selectRows(page, [SAMPLE.ALERTS, SAMPLE.POLYGONS])
  await page.getByText('2 Selected').waitFor()
  await capture('bulk-action-bar')

  await page
    .locator('.bulk-action-bar')
    .getByRole('button', { name: 'Delete' })
    .click()
  await confirmationDialog(page)
  await capture('bulk-delete-confirmation')
  await dismissDialog(page)
}
