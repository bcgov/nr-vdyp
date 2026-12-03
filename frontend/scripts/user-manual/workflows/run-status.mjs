// Workflow: the run progress of a projection in each status.
//
// Queued, Running, Failed and Cancelled By Administrator are shown by
// rewriting the samples' statuses in the browser (see freeze.mjs). The failure
// type is one the backend defines; no failure message is invented.
import { FROZEN_STATUS } from '../freeze.mjs'
import { SAMPLE } from '../seed-data.mjs'
import {
  openProjectionFromRow,
  openProjectionList,
  waitForRow,
} from '../ui.mjs'

export const overrides = {
  [SAMPLE.DRAFT_UPLOAD]: {
    ...FROZEN_STATUS.QUEUED,
    shownAt: '2026-11-20T10:59:00-07:00',
  },
  [SAMPLE.POLYGONS]: {
    ...FROZEN_STATUS.RUNNING,
    shownAt: '2026-11-20T10:58:00-07:00',
    batchMapping: { completedPolygonCount: 4 },
  },
  [SAMPLE.ALERTS]: {
    ...FROZEN_STATUS.FAILED,
    batchMapping: {
      batchFailureTypeCode: { code: 'INPUT', description: 'Processing Inputs' },
    },
  },
  [SAMPLE.STAND]: {
    ...FROZEN_STATUS.ADMN_CNCLD,
    shownAt: '2026-11-20T10:57:00-07:00',
    adminCancelReason: 'Cancelled for scheduled system maintenance.',
  },
}

const PROGRESS = '.run-progress-container'

const captureStatus = async (page, capture, title, name, text) => {
  await openProjectionList(page)
  await waitForRow(page, title)
  await openProjectionFromRow(page, title)
  await page.locator(PROGRESS).getByText(text).first().waitFor()
  await capture(name)
}

export default async ({ page, capture }) => {
  await captureStatus(
    page,
    capture,
    SAMPLE.DRAFT_UPLOAD,
    'run-status-queued',
    'Queued for projection',
  )
  await captureStatus(
    page,
    capture,
    SAMPLE.POLYGONS,
    'run-status-running',
    'Running Projection Model',
  )
  await captureStatus(
    page,
    capture,
    SAMPLE.ALERTS,
    'run-status-failed',
    'Projection Run Failed',
  )
  await captureStatus(
    page,
    capture,
    SAMPLE.STAND,
    'run-status-cancelled',
    'Projection Cancelled by Administrator',
  )
}
