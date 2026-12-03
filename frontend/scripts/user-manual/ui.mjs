// User interface steps shared by the user manual scripts.
//
// Each step acts as a user would and waits for the application to confirm the
// step (the "Step N of M Complete" counter, an enabled button, a status label)
// rather than for a fixed delay. Steps that fill a panel take
// { confirm: false } so a workflow can capture the panel before moving on.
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

/** The open Vuetify menu or dialog overlay. */
const ACTIVE_OVERLAY = '.v-overlay--active'

// ---------------------------------------------------------------------------
// Projection list
// ---------------------------------------------------------------------------

/** Opens the projection list. */
export const openProjectionList = async (page) => {
  await page.goto(baseUrl().href, { timeout: TIMEOUT.PAGE_MS })
  await page
    .locator('h1.page-heading', { hasText: 'My Projections' })
    .waitFor({ timeout: TIMEOUT.PAGE_MS })
}

/** Returns the list row of the projection with the given title. */
export const projectionRow = (page, title) =>
  page.getByRole('row', { name: new RegExp(`\\b${escapeRegExp(title)}\\b`) })

const escapeRegExp = (text) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')

/** Waits until the list shows the projection with the given title. */
export const waitForRow = async (page, title) => {
  await projectionRow(page, title).waitFor({ timeout: TIMEOUT.STEP_MS })
}

/** Short wait before a menu click is retried. */
const MENU_RETRY_MS = 3_000

/**
 * Opens the Actions menu of a projection in the list. A click that lands while
 * another menu is still closing can be lost, so the click is tried twice.
 */
export const openActionsMenu = async (page, title) => {
  const button = page.getByTitle(`Actions for ${title}`, { exact: true })
  const expanded = button.and(page.locator('[aria-expanded="true"]'))
  await button.click()
  try {
    await expanded.waitFor({ timeout: MENU_RETRY_MS })
  } catch {
    await button.click()
    await expanded.waitFor({ timeout: TIMEOUT.STEP_MS })
  }
  await page
    .locator(`${ACTIVE_OVERLAY} .v-list-item:visible`)
    .first()
    .waitFor({ timeout: TIMEOUT.STEP_MS })
}

/** Chooses an item, such as Delete, in the open Actions menu. */
export const chooseMenuItem = async (page, label) => {
  await page
    .locator(`${ACTIVE_OVERLAY} .v-list-item`, { hasText: label })
    .click()
}

/** Waits for the confirmation dialog and returns it. */
export const confirmationDialog = async (page) => {
  const dialog = page.getByRole('dialog')
  await dialog.waitFor({ timeout: TIMEOUT.STEP_MS })
  return dialog
}

/** Dismisses the open confirmation dialog with its Cancel button. Nothing changes. */
export const dismissDialog = async (page) => {
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('button', { name: 'Cancel', exact: true }).click()
  await dialog.waitFor({ state: 'hidden', timeout: TIMEOUT.STEP_MS })
}

/** Ticks the selection check box of each projection. */
export const selectRows = async (page, titles) => {
  for (const title of titles) {
    await projectionRow(page, title).getByRole('checkbox').check()
  }
}

const waitForDetailHeading = async (page, title) => {
  await page
    .getByRole('heading', { name: new RegExp(`: ${escapeRegExp(title)}$`) })
    .waitFor({ timeout: TIMEOUT.PAGE_MS })
}

/** Opens a projection's detail page through its Actions menu item (View or Edit). */
export const openProjection = async (page, title, action = 'View') => {
  await openActionsMenu(page, title)
  await chooseMenuItem(page, action)
  await waitForDetailHeading(page, title)
}

/**
 * Opens a projection's detail page by clicking its row, as a user does for a
 * Queued or Running projection, whose Actions menu has no View item.
 */
export const openProjectionFromRow = async (page, title) => {
  await projectionRow(page, title).getByRole('cell').nth(1).click()
  await waitForDetailHeading(page, title)
}

// ---------------------------------------------------------------------------
// New projection and input panels
// ---------------------------------------------------------------------------

/** Opens the New Projection menu, which offers the input methods. */
export const openNewProjectionMenu = async (page) => {
  await page.getByRole('button', { name: /New Projection/ }).click()
  await page
    .getByText(METHOD.MANUAL_INPUT, { exact: true })
    .last()
    .waitFor({ timeout: TIMEOUT.STEP_MS })
}

/** Chooses the input method in the open New Projection menu. */
export const chooseNewProjectionMethod = async (page, method) => {
  await page.getByText(method, { exact: true }).last().click()
  await page
    .getByRole('textbox', { name: 'Report Title (Required)' })
    .waitFor({ timeout: TIMEOUT.PAGE_MS })
}

/** Starts a new projection with the given input method. */
export const startNewProjection = async (page, method) => {
  await openNewProjectionMenu(page)
  await chooseNewProjectionMethod(page, method)
}

/** Waits until the progress text reports the given number of completed panels. */
const waitForCompletedPanels = async (page, method, completed) => {
  await page
    .getByText(`Step ${completed} of ${PANEL_COUNT[method]} Complete`)
    .waitFor({ timeout: TIMEOUT.STEP_MS })
}

/** Confirms the panel being edited and waits for the progress text to update. */
export const confirmPanel = async (page, method, completed) => {
  await page.getByRole('button', { name: 'Next', exact: true }).first().click()
  await waitForCompletedPanels(page, method, completed)
}

/** Fills the age range fields of the panel being edited. */
export const fillAges = async (page, ages) => {
  await page.locator('[data-testid=starting-age] input').fill(ages.starting)
  await page.locator('[data-testid=finishing-age] input').fill(ages.finishing)
  const increment = page.locator('[data-testid=age-increment] input')
  await increment.fill(ages.increment)
  await increment.press('Tab')
}

/** Fills the Report Details panel. File Upload also takes the ages here. */
export const fillReportDetails = async (
  page,
  seed,
  { confirm = true } = {},
) => {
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
  if (confirm) await confirmPanel(page, seed.method, 1)
}

/** Opens the Add Species dialog and selects the species. The dialog stays open. */
export const chooseSpecies = async (page, stand) => {
  await page.getByRole('button', { name: 'Add Species' }).first().click()
  const dialog = page.getByRole('dialog')
  for (const species of stand.species) {
    await dialog.getByText(species.name, { exact: true }).click()
  }
}

/**
 * Scrolls the species list of the open Add Species dialog so the first chosen
 * species is the top row. Clicking a species scrolls the list by an amount
 * that varies from run to run; this gives every capture the same view.
 */
export const showChosenSpecies = async (page, stand) => {
  const dialog = page.getByRole('dialog')
  const row = dialog
    .locator('.species-row')
    .filter({ hasText: stand.species[0].name })
    .first()
  await row.evaluate((element) => {
    const list = element.closest('.species-list-scroll')
    if (!list) throw new Error('The species list was not found.')
    list.scrollTop =
      element.getBoundingClientRect().top -
      list.getBoundingClientRect().top +
      list.scrollTop
  })
}

/** Confirms the open Add Species dialog. */
export const confirmSpeciesChoice = async (page) => {
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('button', { name: 'Confirm' }).click()
  await dialog.waitFor({ state: 'hidden', timeout: TIMEOUT.STEP_MS })
}

/** Enters the species percentages in the Species Information panel. */
export const fillSpeciesPercentages = async (
  page,
  stand,
  { confirm = true } = {},
) => {
  const percentages = page.getByRole('textbox', { name: 'Percentage' })
  for (const [index, species] of stand.species.entries()) {
    await percentages.nth(index).fill(species.percent)
  }
  await percentages.nth(stand.species.length - 1).press('Tab')
  if (confirm) await confirmPanel(page, METHOD.MANUAL_INPUT, 2)
}

/** Adds the species and their percentages in the Species Information panel. */
export const fillSpeciesInformation = async (page, stand, options = {}) => {
  await chooseSpecies(page, stand)
  await confirmSpeciesChoice(page)
  await fillSpeciesPercentages(page, stand, options)
}

/** Chooses the BEC zone in the Site Information panel and keeps the other defaults. */
export const fillSiteInformation = async (
  page,
  stand,
  { confirm = true } = {},
) => {
  await page.getByRole('combobox').first().click()
  await page
    .getByRole('option', { name: new RegExp(`^${stand.becZone}\\b`) })
    .click()
  // Leave no field focused, so a capture shows the panel at rest.
  await page.evaluate(() => document.activeElement?.blur())
  if (confirm) await confirmPanel(page, METHOD.MANUAL_INPUT, 3)
}

/** Keeps the Stand Information defaults. */
export const confirmStandInformation = async (page) => {
  await confirmPanel(page, METHOD.MANUAL_INPUT, 4)
}

/** Fills the ages in the Report Settings panel (Manual Input). */
export const fillReportSettings = async (
  page,
  ages,
  { confirm = true } = {},
) => {
  await fillAges(page, ages)
  if (confirm) await confirmPanel(page, METHOD.MANUAL_INPUT, 5)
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

/** Waits until Run Projection is enabled. */
export const waitForRunEnabled = async (page) => {
  await page
    .locator('button:enabled', { hasText: 'Run Projection' })
    .waitFor({ timeout: TIMEOUT.STEP_MS })
}

/**
 * Runs the projection and waits for it to finish. Returns 'complete' or
 * 'failed'.
 */
export const runProjection = async (page) => {
  await waitForRunEnabled(page)
  await page.locator('button:enabled', { hasText: 'Run Projection' }).click()

  const complete = page.getByText(RUN_OUTCOME.COMPLETE, { exact: true })
  const failed = page.getByText(RUN_OUTCOME.FAILED, { exact: true })
  await complete.or(failed).first().waitFor({ timeout: TIMEOUT.RUN_MS })
  return (await complete.isVisible()) ? 'complete' : 'failed'
}
