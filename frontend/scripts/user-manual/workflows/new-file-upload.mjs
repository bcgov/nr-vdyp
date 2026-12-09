// Workflow: creating a File Upload projection, panel by panel, up to the point
// where it can be run. The projection is not run; the runner deletes the draft.
import { METHOD, sampleInput } from '../seed-data.mjs'
import {
  attachInputFiles,
  chooseNewProjectionMethod,
  confirmMinimumDbh,
  confirmPanel,
  fillReportDetails,
  openNewProjectionMenu,
  waitForRunEnabled,
} from '../ui.mjs'

const PROJECTION = Object.freeze({
  title: 'Inventory Update',
  description: 'Polygons from the latest inventory files.',
  method: METHOD.FILE_UPLOAD,
  ages: { starting: '10', finishing: '250', increment: '10' },
  files: sampleInput('basic-noback'),
})

export default async ({ page, capture }) => {
  await openNewProjectionMenu(page)
  await capture('new-projection-menu')
  await chooseNewProjectionMethod(page, PROJECTION.method)

  await fillReportDetails(page, PROJECTION, { confirm: false })
  await capture('file-upload-report-details')
  await confirmPanel(page, PROJECTION.method, 1)

  await capture('file-upload-minimum-dbh')
  await confirmMinimumDbh(page)

  await attachInputFiles(page, PROJECTION.files)
  await capture('file-upload-files')

  await waitForRunEnabled(page)
  await capture('file-upload-ready-to-run')
}
