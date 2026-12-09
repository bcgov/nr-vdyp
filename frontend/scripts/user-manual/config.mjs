// Shared settings for the user manual capture scripts.
//
// Screenshots are captured from the local Docker Compose stack only, with the
// Chromium build that `npx playwright-core install chromium` installs.
import path from 'node:path'

export const SCRIPT_DIR = import.meta.dirname
export const REPO_ROOT = path.resolve(SCRIPT_DIR, '..', '..', '..')

/** Sample VDYP7 input files used to seed File Upload projections. */
export const SAMPLE_INPUT_ROOT = path.join(
  REPO_ROOT,
  'lib/vdyp-integration-tests/src/test/resources/ca/bc/gov/nrs/vdyp/integration_tests',
)

/** The manual, its screenshot manifest and its images. */
export const MANUAL_DIR = path.join(REPO_ROOT, 'docs', 'user-manual')
export const MANIFEST_PATH = path.join(MANUAL_DIR, 'screenshots.json')
export const IMAGES_DIR = path.join(MANUAL_DIR, 'images')

/** Raw captures of the last run, before they are copied to IMAGES_DIR. Ignored by git. */
export const CAPTURE_DIR = path.join(SCRIPT_DIR, '.captures')

/** Scripts that each capture the screenshots of one workflow (Phase F). */
export const WORKFLOW_DIR = path.join(SCRIPT_DIR, 'workflows')

/** Folder that holds the saved browser session. It must stay ignored by git. */
export const AUTH_DIR = path.join(SCRIPT_DIR, '.auth')
export const AUTH_STATE_PATH = path.join(AUTH_DIR, 'state.json')

/** Environment variables read by the capture scripts. */
export const ENV = Object.freeze({
  BASE_URL: 'USER_MANUAL_BASE_URL',
  HEADED: 'USER_MANUAL_HEADED',
})

/** The Compose files that start the stack with the user manual settings. */
export const COMPOSE_FILES = Object.freeze([
  'docker-compose.yml',
  'docker-compose.override.yml',
  'docker-compose.user-manual.yml',
])

/** The Compose command, as a user types it from the repository root. */
export const composeCommand = (...args) =>
  [
    'docker compose',
    ...COMPOSE_FILES.map((file) => `-f ${file}`),
    ...args,
  ].join(' ')

export const DEFAULT_BASE_URL = 'http://localhost:5173/'

/** Hosts the capture may open as the application. */
const LOCAL_HOSTS = new Set(['localhost', '127.0.0.1', '[::1]'])

/**
 * A common laptop width, kept narrow so text in the screenshots stays as large
 * as possible when a page of the PDF scales them to fit. At 1280 pixels the
 * projection list cuts off the Last Updated times; below 1280 Vuetify reports a
 * mobile display and the input panels change layout; at 1025 pixels and below
 * the projection list shows cards.
 */
export const VIEWPORT = Object.freeze({ width: 1366, height: 900 })

/**
 * Image pixels per CSS pixel, whatever the display of the machine. The PDF
 * scales a full-width screenshot down to the text width of a page, so the
 * extra pixels keep small text sharp in print. The PDF build shows each image
 * at its CSS size (natural width divided by this factor) at most.
 */
export const DEVICE_SCALE_FACTOR = 1.5

/** Name shown in the page header in place of the signed-in user's name. */
export const SAMPLE_USER_NAME = 'Sample User'

/**
 * Runtime settings the screenshots depend on, as served by the UI container at
 * /env.js. docker-compose.user-manual.yml sets them.
 */
export const REQUIRED_UI_SETTINGS = Object.freeze({
  VITE_SITE_INDICES_TABLE_ENABLED: 'true',
})

/** Time zone of the browser, so displayed times do not depend on the machine. */
export const TIMEZONE = 'America/Vancouver'

export const TIMEOUT = Object.freeze({
  PAGE_MS: 60_000,
  SIGN_IN_MS: 120_000,
  /** Time the user has to sign in, in the browser docs:login opens. */
  USER_SIGN_IN_MS: 300_000,
  SESSION_CHECK_MS: 30_000,
  STEP_MS: 30_000,
  RUN_MS: 600_000,
})

/**
 * Returns the application URL. Only a local development host is accepted,
 * because the manual is captured from the local stack only.
 */
export const baseUrl = () => {
  const value = process.env[ENV.BASE_URL] || DEFAULT_BASE_URL
  const url = new URL(value)
  if (!LOCAL_HOSTS.has(url.hostname)) {
    throw new Error(
      `${ENV.BASE_URL} must point at the local stack (localhost), not ${url.host}.`,
    )
  }
  return url
}

export const isHeaded = () => process.env[ENV.HEADED] === '1'
