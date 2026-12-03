// Workflow: the My Projections page with a projection in each status.
//
// Queued, Running, Failed and Cancelled By Administrator are shown by
// rewriting the samples' statuses in the browser (see freeze.mjs). A sample
// whose title or description would not suit its shown status is also given a
// title and description that do, for this screenshot only.
import { FROZEN_STATUS } from '../freeze.mjs'
import { SAMPLE } from '../seed-data.mjs'
import { waitForRow } from '../ui.mjs'

/** The draft upload sample, shown as a queued projection. */
const QUEUED_TITLE = 'Coastal Polygons'

export const overrides = {
  [SAMPLE.DRAFT_UPLOAD]: {
    ...FROZEN_STATUS.QUEUED,
    reportTitle: QUEUED_TITLE,
    reportDescription: 'Submitted polygon and layer files.',
  },
  [SAMPLE.POLYGONS]: {
    ...FROZEN_STATUS.RUNNING,
    batchMapping: { completedPolygonCount: 4 },
  },
  [SAMPLE.ALERTS]: {
    ...FROZEN_STATUS.FAILED,
    batchMapping: {
      batchFailureTypeCode: { code: 'INPUT', description: 'Processing Inputs' },
    },
  },
  [SAMPLE.STAND]: { ...FROZEN_STATUS.ADMN_CNCLD },
}

export default async ({ page, capture }) => {
  await waitForRow(page, QUEUED_TITLE)
  // The list labels a projection cancelled by an administrator "Cancelled".
  await page.getByText('Queued', { exact: true }).first().waitFor()
  await capture('projection-list-statuses')
}
