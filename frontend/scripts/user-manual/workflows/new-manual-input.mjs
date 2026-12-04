// Workflow: creating a Manual Input projection, panel by panel, up to the point
// where it can be run. The projection is not run; the runner deletes the draft.
import { MANUAL_STAND, METHOD } from '../seed-data.mjs'
import {
  chooseSpecies,
  confirmPanel,
  confirmSpeciesChoice,
  confirmStandInformation,
  fillReportDetails,
  fillReportSettings,
  fillSiteInformation,
  fillSpeciesPercentages,
  showChosenSpecies,
  startNewProjection,
  waitForRunEnabled,
} from '../ui.mjs'

const PROJECTION = Object.freeze({
  title: 'Pine Spruce Yield',
  description: 'Yield of a lodgepole pine and white spruce stand.',
  method: METHOD.MANUAL_INPUT,
  stand: MANUAL_STAND,
  ages: { starting: '10', finishing: '250', increment: '10' },
})

export default async ({ page, capture }) => {
  await startNewProjection(page, PROJECTION.method)
  await fillReportDetails(page, PROJECTION, { confirm: false })
  await capture('manual-input-report-details')
  await confirmPanel(page, PROJECTION.method, 1)

  await chooseSpecies(page, PROJECTION.stand)
  await showChosenSpecies(page, PROJECTION.stand)
  await capture('manual-input-add-species')
  await confirmSpeciesChoice(page)
  await fillSpeciesPercentages(page, PROJECTION.stand, { confirm: false })
  await capture('manual-input-species')
  await confirmPanel(page, PROJECTION.method, 2)

  await fillSiteInformation(page, PROJECTION.stand, { confirm: false })
  await capture('manual-input-site')
  await confirmPanel(page, PROJECTION.method, 3)

  await capture('manual-input-stand')
  await confirmStandInformation(page)

  await fillReportSettings(page, PROJECTION.ages, { confirm: false })
  await capture('manual-input-report-settings')
  await confirmPanel(page, PROJECTION.method, 5)

  await waitForRunEnabled(page)
  await capture('manual-input-ready-to-run')
}
