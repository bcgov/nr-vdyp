// Workflow: the Actions menu of a projection and its confirmation dialogs.
//
// Each dialog is dismissed with Cancel, so no projection changes. The list is
// reloaded after each capture, because a menu captured with animations
// disabled does not always close again.
import { FROZEN_STATUS } from '../freeze.mjs'
import { SAMPLE } from '../seed-data.mjs'
import {
  chooseMenuItem,
  confirmationDialog,
  dismissDialog,
  openActionsMenu,
  openProjectionList,
  waitForRow,
} from '../ui.mjs'

/** A running projection offers Cancel in its Actions menu. */
export const overrides = {
  [SAMPLE.POLYGONS]: {
    ...FROZEN_STATUS.RUNNING,
    batchMapping: { completedPolygonCount: 4 },
  },
}

const reloadList = async (page) => {
  await openProjectionList(page)
  await waitForRow(page, SAMPLE.DRAFT_UPLOAD)
}

const captureMenu = async (page, capture, title, name) => {
  await openActionsMenu(page, title)
  await capture(name)
  await reloadList(page)
}

const captureDialog = async (page, capture, title, item, name) => {
  await openActionsMenu(page, title)
  await chooseMenuItem(page, item)
  await confirmationDialog(page)
  await capture(name)
  await dismissDialog(page)
  await reloadList(page)
}

export default async ({ page, capture }) => {
  await waitForRow(page, SAMPLE.DRAFT_UPLOAD)
  await captureMenu(page, capture, SAMPLE.DRAFT_STAND, 'actions-menu-draft')
  await captureMenu(page, capture, SAMPLE.ALERTS, 'actions-menu-ready')
  await captureMenu(page, capture, SAMPLE.POLYGONS, 'actions-menu-running')
  await captureDialog(
    page,
    capture,
    SAMPLE.ALERTS,
    'Duplicate',
    'duplicate-confirmation',
  )
  await captureDialog(
    page,
    capture,
    SAMPLE.ALERTS,
    'Delete',
    'delete-confirmation',
  )
  await captureDialog(
    page,
    capture,
    SAMPLE.POLYGONS,
    'Cancel',
    'cancel-confirmation',
  )
}
