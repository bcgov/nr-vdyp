// Workflow: two representative validation messages.
//
// - File Upload: a finishing age before the starting age, shown after Next.
// - Manual Input: species percentages that do not add up to 100%.
// The runner deletes the drafts this workflow creates.
import { MANUAL_STAND, METHOD } from '../seed-data.mjs'
import {
  chooseSpecies,
  confirmSpeciesChoice,
  fillAges,
  fillReportDetails,
  fillSpeciesPercentages,
  openProjectionList,
  startNewProjection,
} from '../ui.mjs'

const AGE_MESSAGE = "'Finish Age' must be at least as great as the 'Start Age'"
const TOTAL_MESSAGE = 'Percentages must add up to 100%'

const UNEVEN_STAND = Object.freeze({
  ...MANUAL_STAND,
  species: [
    { name: 'Lodgepole Pine', percent: '70' },
    { name: 'White Spruce', percent: '20' },
  ],
})

export default async ({ page, capture }) => {
  await startNewProjection(page, METHOD.FILE_UPLOAD)
  await page
    .getByRole('textbox', { name: 'Report Title (Required)' })
    .fill('Age Range Check')
  await fillAges(page, { starting: '200', finishing: '100', increment: '10' })
  await page.getByRole('button', { name: 'Next', exact: true }).first().click()
  await page.getByRole('alert').filter({ hasText: AGE_MESSAGE }).waitFor()
  await capture('validation-age-range')

  await openProjectionList(page)
  await startNewProjection(page, METHOD.MANUAL_INPUT)
  await fillReportDetails(page, {
    title: 'Species Total Check',
    method: METHOD.MANUAL_INPUT,
  })
  await chooseSpecies(page, UNEVEN_STAND)
  await confirmSpeciesChoice(page)
  await fillSpeciesPercentages(page, UNEVEN_STAND, { confirm: false })
  await page.getByText(TOTAL_MESSAGE).waitFor()
  await capture('validation-species-total')
}
