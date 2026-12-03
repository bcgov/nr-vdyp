// Workflow: the My Projections page with a projection in each status.
//
// Queued, Running, Failed and Cancelled By Administrator are shown by
// rewriting the samples' statuses in the browser (see freeze.mjs).
import { FROZEN_STATUS } from '../freeze.mjs'
import { SAMPLE } from '../seed-data.mjs'
import { waitForRow } from '../ui.mjs'

export const overrides = {
  [SAMPLE.DRAFT_UPLOAD]: { ...FROZEN_STATUS.QUEUED },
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
  await waitForRow(page, SAMPLE.DRAFT_UPLOAD)
  // The list labels a projection cancelled by an administrator "Cancelled".
  await page.getByText('Queued', { exact: true }).first().waitFor()
  await capture('projection-list-statuses')
}
