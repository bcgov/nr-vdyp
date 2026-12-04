// Checks of the signed-in application that the capture needs before it
// starts, shared by screenshots.mjs and doctor.mjs (VDYP-1511).
import { REQUIRED_UI_SETTINGS } from './config.mjs'
import { checkSamples } from './samples.mjs'

/**
 * Returns a problem when the UI container does not serve the settings the
 * screenshots need, or null.
 *
 * @param {import('playwright-core').Page} page the signed-in application page
 */
export const uiSettingsProblem = async (page) => {
  const config = await page.evaluate(() => window.config ?? {})
  const wrong = Object.entries(REQUIRED_UI_SETTINGS).filter(
    ([key, value]) => String(config[key]) !== value,
  )
  if (wrong.length === 0) return null
  return (
    `The UI container needs ${wrong.map(([k, v]) => `${k}=${v}`).join(', ')}. ` +
    'Start vdyp-ui with docker-compose.user-manual.yml.'
  )
}

/**
 * Returns { notReady, others }: notReady lists each sample projection that is
 * missing, duplicated or in an unexpected status, and others is a problem
 * when projections that are not samples would appear in screenshots, or null.
 *
 * @param {import('playwright-core').Page} page the signed-in application page
 */
export const sampleProblems = async (page) => {
  const { problems, otherCount } = await checkSamples(page)
  return {
    notReady: problems,
    others:
      otherCount > 0
        ? `${otherCount} projection(s) that are not samples would appear in screenshots; delete them first`
        : null,
  }
}
