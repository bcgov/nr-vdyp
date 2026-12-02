// Fixed times and statuses for the user manual screenshots (VDYP-1511).
//
// Screenshots must not change between runs. freezeForCapture fixes the
// browser clock and rewrites the projection API responses the browser
// receives, so every sample projection shows the same times on each run, and
// a sample can be shown in a status a standard user cannot hold still
// (Queued, Running, Stuck, Failed, Cancelled By Administrator). Nothing is
// written back to the backend.
import { SEED_PROJECTIONS } from './seed-data.mjs'

/**
 * The time the browser reports as now while capturing. Times use UTC-7, which
 * the time zone data in the bundled Chromium gives Vancouver in November 2026.
 */
export const FIXED_NOW = '2026-11-20T11:00:00-07:00'

const MINUTE_MS = 60_000
const HOUR_MS = 60 * MINUTE_MS

/** Display labels of the backend status codes (frontend PROJECTION_STATUS). */
const STATUS_LABEL = Object.freeze({
  DRAFT: 'Draft',
  QUEUED: 'Queued',
  RUNNING: 'Running',
  STUCK: 'Stuck',
  READY: 'Ready',
  FAILED: 'Failed',
  ADMN_CNCLD: 'Cancelled By Administrator',
})

/**
 * Status overrides for samples that were run. Spread one into the overrides
 * passed to freezeForCapture and add the detail the screenshot needs, for
 * example { ...FROZEN_STATUS.RUNNING, batchMapping: { completedPolygonCount: 4 } }.
 * An override may also set its own shownAt, for example to show a short
 * elapsed time for a running projection.
 */
export const FROZEN_STATUS = Object.freeze({
  QUEUED: { code: 'QUEUED', startDate: null, endDate: null },
  RUNNING: { code: 'RUNNING', endDate: null },
  STUCK: { code: 'STUCK', endDate: null },
  FAILED: { code: 'FAILED' },
  ADMN_CNCLD: { code: 'ADMN_CNCLD', endDate: null },
})

/** Fixed time of each timestamp, relative to the sample's shownAt time. */
const OFFSET_MS = Object.freeze({
  createDate: -12 * MINUTE_MS,
  queuedDate: -50_000,
  startDate: -45_000,
  endDate: 0,
  lastUpdatedDate: 0,
})

const SHOWN_AT_MS = new Map(
  SEED_PROJECTIONS.map((seed) => [seed.title, Date.parse(seed.shownAt)]),
)

const iso = (ms) => new Date(ms).toISOString()

/**
 * Sets every timestamp the backend supplied to a fixed time. The expiry keeps
 * the retention period the backend applied, rounded to the hour.
 */
const freezeTimestamps = (projection, shownAtMs) => {
  const retentionMs =
    Date.parse(projection.expiryDate) - Date.parse(projection.lastUpdatedDate)
  for (const [field, offset] of Object.entries(OFFSET_MS)) {
    if (projection[field] != null) projection[field] = iso(shownAtMs + offset)
  }
  if (projection.expiryDate != null && Number.isFinite(retentionMs)) {
    projection.expiryDate = iso(
      shownAtMs + Math.round(retentionMs / HOUR_MS) * HOUR_MS,
    )
  }
  if (projection.batchMapping?.lastProgressTime != null) {
    projection.batchMapping.lastProgressTime = iso(shownAtMs)
  }
}

const applyOverride = (projection, override) => {
  const { code, batchMapping, ...fields } = override
  delete fields.shownAt
  if (code) {
    projection.projectionStatusCode = {
      ...(projection.projectionStatusCode ?? {}),
      code,
      description: STATUS_LABEL[code],
    }
  }
  Object.assign(projection, fields)
  if (batchMapping) {
    projection.batchMapping = {
      ...(projection.batchMapping ?? {}),
      ...batchMapping,
    }
  }
}

const isProjection = (value) =>
  value !== null && typeof value === 'object' && 'reportTitle' in value

const freezeProjection = (projection, overrides) => {
  if (!SHOWN_AT_MS.has(projection.reportTitle)) return
  const override = overrides[projection.reportTitle] ?? {}
  const shownAtMs = override.shownAt
    ? Date.parse(override.shownAt)
    : SHOWN_AT_MS.get(projection.reportTitle)
  freezeTimestamps(projection, shownAtMs)
  applyOverride(projection, override)
}

const isProjectionApi = (url) => url.pathname.startsWith('/api/v8/projection')

/**
 * Fixes the browser clock and rewrites the projection API responses.
 * Call it before opening the page to capture.
 *
 * @param {import('playwright-core').BrowserContext} context
 * @param {Record<string, object>} [overrides] status overrides by sample title
 */
export const freezeForCapture = async (context, overrides = {}) => {
  const unknown = Object.keys(overrides).filter(
    (title) => !SHOWN_AT_MS.has(title),
  )
  if (unknown.length > 0) {
    throw new Error(`Overrides name unknown samples: ${unknown.join(', ')}`)
  }
  await context.clock.setFixedTime(new Date(FIXED_NOW))
  await context.route(isProjectionApi, async (route) => {
    if (route.request().method() !== 'GET') {
      await route.fallback()
      return
    }
    const response = await route.fetch()
    const contentType = response.headers()['content-type'] ?? ''
    if (!response.ok() || !contentType.includes('application/json')) {
      await route.fulfill({ response })
      return
    }
    const body = await response.json()
    for (const item of Array.isArray(body) ? body : [body]) {
      if (isProjection(item)) freezeProjection(item, overrides)
    }
    await route.fulfill({ response, json: body })
  })
}
