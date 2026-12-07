// Business BCeID sign-in for the user manual capture scripts.
//
// The scripts never handle credentials. docs:login opens a visible browser
// and the user signs in there, on the BC Gov sign-in pages. The browser
// session is then saved to AUTH_STATE_PATH, which must be ignored by git, and
// later runs reuse it. When the saved session is missing or has expired, every
// script except docs:login stops with SESSION_EXPIRED_MESSAGE.
import { execFileSync } from 'node:child_process'
import { chmodSync, existsSync, mkdirSync } from 'node:fs'

import {
  AUTH_DIR,
  AUTH_STATE_PATH,
  DEVICE_SCALE_FACTOR,
  TIMEOUT,
  TIMEZONE,
  VIEWPORT,
  baseUrl,
} from './config.mjs'
import { composeCommand } from './stack.mjs'

/** Shown when a sign-in is needed but the script does not sign in. */
export const SESSION_EXPIRED_MESSAGE =
  'The saved sign-in session has expired or is missing. Run "npm run docs:login" in frontend/ to sign in. See docs/user-manual/CONTRIBUTING.md.'

/** Selectors on the application and the BC Gov sign-in page. */
const SELECTOR = Object.freeze({
  BCEID_BUSINESS_BUTTON: '#social-bceidbusiness',
  PROJECTION_LIST_HEADING: 'h1.page-heading',
})

const PROJECTION_LIST_TITLE = 'My Projections'

/** Fails unless git ignores the saved session, so it can never be committed. */
export const assertSessionIgnored = () => {
  try {
    execFileSync('git', ['check-ignore', '-q', AUTH_STATE_PATH], {
      stdio: 'ignore',
    })
  } catch {
    throw new Error(
      `${AUTH_STATE_PATH} is not ignored by git. Refusing to save the browser session.`,
    )
  }
}

const projectionListHeading = (page) =>
  page.locator(SELECTOR.PROJECTION_LIST_HEADING, {
    hasText: PROJECTION_LIST_TITLE,
  })

/**
 * Opens the application and reports whether the session is already signed in.
 * Returns 'signed-in' or 'sign-in-required'.
 */
const openApplication = async (page) => {
  try {
    await page.goto(baseUrl().href, { timeout: TIMEOUT.PAGE_MS })
  } catch (error) {
    if (!error.message.includes('ERR_CONNECTION_REFUSED')) throw error
    throw new Error(
      `The local stack is not running at ${baseUrl().origin}. Start it from the repository root: ${composeCommand('up -d --build')}`,
    )
  }
  const signedIn = projectionListHeading(page)
  const providerChoice = page.locator(SELECTOR.BCEID_BUSINESS_BUTTON)
  await signedIn.or(providerChoice).first().waitFor({
    state: 'visible',
    timeout: TIMEOUT.SIGN_IN_MS,
  })
  return (await signedIn.isVisible()) ? 'signed-in' : 'sign-in-required'
}

/** Waits for the user to sign in, in the visible browser, and return to the application. */
const waitForUserSignIn = async (page) => {
  const minutes = Math.round(TIMEOUT.USER_SIGN_IN_MS / 60_000)
  console.log(
    `Sign in with your Business BCeID account in the browser window that opened. Waiting up to ${minutes} minutes.`,
  )
  const appOrigin = baseUrl().origin
  try {
    await page.waitForURL((url) => url.origin === appOrigin, {
      timeout: TIMEOUT.USER_SIGN_IN_MS,
    })
    await projectionListHeading(page).waitFor({
      state: 'visible',
      timeout: TIMEOUT.USER_SIGN_IN_MS,
    })
  } catch (error) {
    if (page.isClosed())
      throw new Error(
        'The browser window was closed before the sign-in finished.',
      )
    if (error.name === 'TimeoutError') {
      throw new Error(`The sign-in did not finish within ${minutes} minutes.`)
    }
    throw error
  }
}

/** Saves the browser session for later runs. */
const saveSession = async (context) => {
  assertSessionIgnored()
  mkdirSync(AUTH_DIR, { recursive: true })
  await context.storageState({ path: AUTH_STATE_PATH })
  chmodSync(AUTH_STATE_PATH, 0o600)
}

/**
 * Returns a browser context that is signed in to the application, with the
 * projection list open on the returned page. The saved session is reused when
 * it is still valid. Otherwise, with interactive set, the user signs in in the
 * browser and the session is saved; without it, the call fails with
 * SESSION_EXPIRED_MESSAGE.
 *
 * @param {import('playwright-core').Browser} browser
 * @param {{ fresh?: boolean, interactive?: boolean }} [options] fresh ignores
 *   any saved session; interactive waits for the user to sign in in the
 *   browser, which must then be visible (only docs:login sets it)
 * @returns {Promise<{ context: import('playwright-core').BrowserContext, page: import('playwright-core').Page, reusedSession: boolean }>}
 */
export const newSignedInContext = async (browser, options = {}) => {
  const useSavedSession = !options.fresh && existsSync(AUTH_STATE_PATH)
  const context = await browser.newContext({
    viewport: VIEWPORT,
    deviceScaleFactor: DEVICE_SCALE_FACTOR,
    timezoneId: TIMEZONE,
    storageState: useSavedSession ? AUTH_STATE_PATH : undefined,
  })
  try {
    const page = await context.newPage()
    if ((await openApplication(page)) === 'signed-in') {
      return { context, page, reusedSession: true }
    }
    if (!options.interactive) throw new Error(SESSION_EXPIRED_MESSAGE)
    await waitForUserSignIn(page)
    await saveSession(context)
    return { context, page, reusedSession: false }
  } catch (error) {
    await context.close()
    throw error
  }
}
