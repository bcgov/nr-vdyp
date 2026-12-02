// Projection API access for the user manual scripts (VDYP-1511).
//
// Used only to list and delete the signed-in user's projections. Projections
// are created through the user interface, as a user would (see ui.mjs).
// Requests go through the UI origin, which proxies /api/* to the backend, with
// the access token the application keeps in session storage.
import { baseUrl } from './config.mjs'

/** Session storage key of the application session (frontend/src/utils/authSession.ts). */
const AUTH_SESSION_KEY = Buffer.from('vdyp-auth-user').toString('base64')

const PROJECTION_PATH = 'api/v8/projection/'

/** Statuses in which a projection must be cancelled before it can be deleted. */
const ACTIVE_STATUS_CODES = new Set(['QUEUED', 'RUNNING', 'STUCK'])

/** Reads the access token from the signed-in application page. */
const readAccessToken = async (page) => {
  const token = await page.evaluate((key) => {
    const raw = sessionStorage.getItem(key)
    if (!raw) return null
    try {
      return JSON.parse(atob(raw)).accessToken ?? null
    } catch {
      return null
    }
  }, AUTH_SESSION_KEY)
  if (typeof token !== 'string' || token === '') {
    throw new Error(
      'The application page holds no access token. Run npm run docs:login.',
    )
  }
  return token
}

const projectionUrl = (path = '') =>
  new URL(`${PROJECTION_PATH}${path}`, baseUrl()).href

const send = async (page, method, path, what, data) => {
  const token = await readAccessToken(page)
  const response = await page.context().request.fetch(projectionUrl(path), {
    method,
    headers: { Authorization: `Bearer ${token}` },
    data,
  })
  if (!response.ok()) {
    throw new Error(`${what} failed with HTTP ${response.status()}.`)
  }
  return response
}

/** Returns the signed-in user's projections. */
export const listMyProjections = async (page) =>
  (await send(page, 'GET', 'me', 'Listing projections')).json()

/** Returns the status code of a projection, for example DRAFT or READY. */
export const statusCodeOf = (projection) =>
  projection.projectionStatusCode?.code ?? 'DRAFT'

/**
 * Deletes one of the signed-in user's projections, cancelling it first when it
 * is queued or running.
 */
export const deleteProjection = async (page, projection) => {
  const guid = encodeURIComponent(projection.projectionGUID)
  if (ACTIVE_STATUS_CODES.has(statusCodeOf(projection))) {
    await send(page, 'POST', `${guid}/cancel`, 'Cancelling a projection', {})
  }
  await send(page, 'DELETE', guid, 'Deleting a projection')
}
