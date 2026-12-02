// Shared settings for the user manual capture scripts (VDYP-1511).
//
// Screenshots are captured from the local Docker Compose stack only, with the
// Chromium build that `npx playwright-core install chromium` installs.
import path from 'node:path'

export const SCRIPT_DIR = import.meta.dirname

/** Folder that holds the saved browser session. It must stay ignored by git. */
export const AUTH_DIR = path.join(SCRIPT_DIR, '.auth')
export const AUTH_STATE_PATH = path.join(AUTH_DIR, 'state.json')

/** Environment variables read by the capture scripts. */
export const ENV = Object.freeze({
  USERNAME: 'USER_MANUAL_BCEID_USERNAME',
  PASSWORD: 'USER_MANUAL_BCEID_PASSWORD',
  BASE_URL: 'USER_MANUAL_BASE_URL',
  HEADED: 'USER_MANUAL_HEADED',
})

export const DEFAULT_BASE_URL = 'http://localhost:5173/'

/** Hosts the capture may open as the application. */
const LOCAL_HOSTS = new Set(['localhost', '127.0.0.1', '[::1]'])

export const VIEWPORT = Object.freeze({ width: 1440, height: 900 })

export const TIMEOUT = Object.freeze({
  PAGE_MS: 60_000,
  SIGN_IN_MS: 120_000,
  SESSION_CHECK_MS: 30_000,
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
