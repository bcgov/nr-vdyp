// Workflow: the results of completed projections.
//
// A File Upload projection's results are downloaded; a Manual Input
// projection also shows them in tabs.
import { replaceText } from '../capture.mjs'
import { SAMPLE } from '../seed-data.mjs'
import {
  openProjection,
  openProjectionFromRow,
  openProjectionList,
  waitForRow,
} from '../ui.mjs'

/** The run time in the Progress Log differs on every run. */
const DURATION = /Total Duration: \d+ms/
const FIXED_DURATION = 'Total Duration: 450ms'

const showTab = async (page, label, text) => {
  await page.getByRole('tab', { name: label }).click()
  await page.getByText(text).first().waitFor()
}

export default async ({ page, capture }) => {
  await waitForRow(page, SAMPLE.POLYGONS)
  await openProjectionFromRow(page, SAMPLE.POLYGONS)
  await page.getByText('Projection Complete', { exact: true }).waitFor()
  await capture('file-upload-results')

  await page
    .getByRole('button', { name: /Download/ })
    .first()
    .click()
  await page.getByRole('listbox').waitFor()
  await capture('file-upload-download-menu')

  await openProjectionList(page)
  await waitForRow(page, SAMPLE.STAND)
  await openProjection(page, SAMPLE.STAND, 'View')

  await showTab(page, 'Yield Table', 'TABLE PROPERTIES')
  await capture('manual-input-yield-table')

  await showTab(page, 'Progress Log', 'Processing summary')
  await replaceText(page, DURATION, FIXED_DURATION)
  await capture('manual-input-progress-log')

  await showTab(page, 'Alert Log', 'SUCCESS')
  await capture('manual-input-alert-log')
}
