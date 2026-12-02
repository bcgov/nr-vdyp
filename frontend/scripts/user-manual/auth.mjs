// Business BCeID sign-in for the user manual capture scripts (VDYP-1511).
//
// Credentials are read from environment variables at run time and are never
// written to disk or to the console. The browser session is saved to
// AUTH_STATE_PATH, which must be ignored by git, so later runs can skip the
// sign-in.
import { execFileSync } from 'node:child_process'
import { chmodSync, existsSync, mkdirSync } from 'node:fs'

import {
  AUTH_DIR,
  AUTH_STATE_PATH,
  DEVICE_SCALE_FACTOR,
  ENV,
  TIMEOUT,
  TIMEZONE,
  VIEWPORT,
  baseUrl,
} from './config.mjs'

/** Selectors on the BC Gov sign-in pages, as used by the existing ZAP sign-in spec. */
const SELECTOR = Object.freeze({
  BCEID_BUSINESS_BUTTON: '#social-bceidbusiness',
  BCEID_USERNAME: '#user',
  BCEID_PASSWORD: '#password',
  BCEID_SUBMIT: '[name=btnSubmit]',
  PROJECTION_LIST_HEADING: 'h1.page-heading',
})

const PROJECTION_LIST_TITLE = 'My Projections'

/** Returns the value of a required environment variable, or fails naming it. */
export const requiredEnv = (name) => {
  const value = process.env[name]
  if (typeof value !== 'string' || value.trim() === '') {
    throw new Error(
      `Environment variable ${name} is not set. See docs/user-manual/CONTRIBUTING.md.`,
    )
  }
  return value
}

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

/** Fails unless the page is served over HTTPS from a gov.bc.ca host. */
const assertGovSignInPage = (page) => {
  const url = new URL(page.url())
  if (url.protocol !== 'https:' || !url.hostname.endsWith('.gov.bc.ca')) {
    throw new Error(
      `Unexpected sign-in page ${url.origin}. Credentials are only entered on HTTPS gov.bc.ca pages.`,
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
  await page.goto(baseUrl().href, { timeout: TIMEOUT.PAGE_MS })
  const signedIn = projectionListHeading(page)
  const providerChoice = page.locator(SELECTOR.BCEID_BUSINESS_BUTTON)
  await signedIn.or(providerChoice).first().waitFor({
    state: 'visible',
    timeout: TIMEOUT.SIGN_IN_MS,
  })
  return (await signedIn.isVisible()) ? 'signed-in' : 'sign-in-required'
}

/** Signs in through BC Gov Common Single Sign-on with Business BCeID. */
const signInWithBusinessBceid = async (page) => {
  const username = requiredEnv(ENV.USERNAME)
  const password = requiredEnv(ENV.PASSWORD)

  assertGovSignInPage(page)
  await page.locator(SELECTOR.BCEID_BUSINESS_BUTTON).click()

  const usernameField = page.locator(SELECTOR.BCEID_USERNAME)
  await usernameField.waitFor({ state: 'visible', timeout: TIMEOUT.PAGE_MS })
  assertGovSignInPage(page)
  await usernameField.fill(username)
  await page.locator(SELECTOR.BCEID_PASSWORD).fill(password)
  await page.locator(SELECTOR.BCEID_SUBMIT).click()

  const appOrigin = baseUrl().origin
  await page.waitForURL((url) => url.origin === appOrigin, {
    timeout: TIMEOUT.SIGN_IN_MS,
  })
  await projectionListHeading(page).waitFor({
    state: 'visible',
    timeout: TIMEOUT.SIGN_IN_MS,
  })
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
 * it is still valid; otherwise the user is signed in and the session saved.
 *
 * @param {import('playwright-core').Browser} browser
 * @param {{ fresh?: boolean }} [options] fresh ignores any saved session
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
    await signInWithBusinessBceid(page)
    await saveSession(context)
    return { context, page, reusedSession: false }
  } catch (error) {
    await context.close()
    throw error
  }
}
