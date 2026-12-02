// User interface steps shared by the user manual scripts (VDYP-1511).
//
// Each step acts as a user would and waits for the application to confirm the
// step (the "Step N of M Complete" counter, an enabled button, a status label)
// rather than for a fixed delay.
import { TIMEOUT, baseUrl } from './config.mjs'
import { METHOD } from './seed-data.mjs'

/** Number of input panels for each method, as counted by the progress text. */
const PANEL_COUNT = Object.freeze({
  [METHOD.FILE_UPLOAD]: 3,
  [METHOD.MANUAL_INPUT]: 5,
})

const RUN_OUTCOME = Object.freeze({
  COMPLETE: 'Projection Complete',
  FAILED: 'Projection Run Failed',
})

/** Opens the projection list. */
export const openProjectionList = async (page) => {
  await page.goto(baseUrl().href, { timeout: TIMEOUT.PAGE_MS })
  await page
    .locator('h1.page-heading', { hasText: 'My Projections' })
    .waitFor({ timeout: TIMEOUT.PAGE_MS })
}

/** Starts a new projection with the given input method. */
export const startNewProjection = async (page, method) => {
  await page.getByRole('button', { name: /New Projection/ }).click()
  await page.getByText(method, { exact: true }).last().click()
  await page
    .getByRole('textbox', { name: 'Report Title (Required)' })
    .waitFor({ timeout: TIMEOUT.PAGE_MS })
}

/** Waits until the progress text reports the given number of completed panels. */
const waitForCompletedPanels = async (page, method, completed) => {
  await page
    .getByText(`Step ${completed} of ${PANEL_COUNT[method]} Complete`)
    .waitFor({ timeout: TIMEOUT.STEP_MS })
}

/** Confirms the panel being edited and waits for the progress text to update. */
const confirmPanel = async (page, method, completed) => {
  await page.getByRole('button', { name: 'Next', exact: true }).first().click()
  await waitForCompletedPanels(page, method, completed)
}

const fillAges = async (page, ages) => {
  await page.locator('[data-testid=starting-age] input').fill(ages.starting)
  await page.locator('[data-testid=finishing-age] input').fill(ages.finishing)
  const increment = page.locator('[data-testid=age-increment] input')
  await increment.fill(ages.increment)
  await increment.press('Tab')
}

/** Fills the Report Details panel. File Upload also takes the ages here. */
export const fillReportDetails = async (page, seed) => {
  await page
    .getByRole('textbox', { name: 'Report Title (Required)' })
    .fill(seed.title)
  if (seed.description) {
    await page
      .getByRole('textbox', { name: 'Description' })
      .fill(seed.description)
  }
  if (seed.method === METHOD.FILE_UPLOAD && seed.ages) {
    await fillAges(page, seed.ages)
  }
  await confirmPanel(page, seed.method, 1)
}

/** Adds the species and their percentages in the Species Information panel. */
export const fillSpeciesInformation = async (page, stand) => {
  await page.getByRole('button', { name: 'Add Species' }).first().click()
  const dialog = page.getByRole('dialog')
  for (const species of stand.species) {
    await dialog.getByText(species.name, { exact: true }).click()
  }
  await dialog.getByRole('button', { name: 'Confirm' }).click()
  await dialog.waitFor({ state: 'hidden', timeout: TIMEOUT.STEP_MS })

  const percentages = page.getByRole('textbox', { name: 'Percentage' })
  for (const [index, species] of stand.species.entries()) {
    await percentages.nth(index).fill(species.percent)
  }
  await percentages.nth(stand.species.length - 1).press('Tab')
  await confirmPanel(page, METHOD.MANUAL_INPUT, 2)
}

/** Chooses the BEC zone in the Site Information panel and keeps the other defaults. */
export const fillSiteInformation = async (page, stand) => {
  await page.getByRole('combobox').first().click()
  await page
    .getByRole('option', { name: new RegExp(`^${stand.becZone}\\b`) })
    .click()
  await confirmPanel(page, METHOD.MANUAL_INPUT, 3)
}

/** Keeps the Stand Information defaults. */
export const confirmStandInformation = async (page) => {
  await confirmPanel(page, METHOD.MANUAL_INPUT, 4)
}

/** Fills the ages in the Report Settings panel (Manual Input). */
export const fillReportSettings = async (page, ages) => {
  await fillAges(page, ages)
  await confirmPanel(page, METHOD.MANUAL_INPUT, 5)
}

/** Keeps the Minimum DBH defaults (File Upload). */
export const confirmMinimumDbh = async (page) => {
  await confirmPanel(page, METHOD.FILE_UPLOAD, 2)
}

/** Attaches the polygon and layer files. Each file uploads when it is chosen. */
export const attachInputFiles = async (page, files) => {
  const inputs = page.locator('input[type=file]')
  await inputs.nth(0).setInputFiles(files.polygonFile)
  await inputs.nth(1).setInputFiles(files.layerFile)
  await waitForCompletedPanels(page, METHOD.FILE_UPLOAD, 3)
}

/**
 * Runs the projection and waits for it to finish. Returns 'complete' or
 * 'failed'.
 */
export const runProjection = async (page) => {
  const run = page.locator('button:enabled', { hasText: 'Run Projection' })
  await run.waitFor({ timeout: TIMEOUT.STEP_MS })
  await run.click()

  const complete = page.getByText(RUN_OUTCOME.COMPLETE, { exact: true })
  const failed = page.getByText(RUN_OUTCOME.FAILED, { exact: true })
  await complete.or(failed).first().waitFor({ timeout: TIMEOUT.RUN_MS })
  return (await complete.isVisible()) ? 'complete' : 'failed'
}
