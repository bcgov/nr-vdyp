// Fixed times, statuses and random values for the user manual screenshots.
//
// Screenshots must not change between runs. stabilizeBrowser fixes the browser
// clock and its random numbers, so values the application generates (such as
// the Manual Input polygon number) repeat. freezeForCapture also rewrites the
// projection API responses the browser receives, so every projection shows the
// same times on each run, and a sample can be shown in a status a standard
// user cannot hold still (Queued, Running, Stuck, Failed, Cancelled By
// Administrator). Nothing is written back to the backend.
import { SEED_PROJECTIONS } from './seed-data.mjs'

/**
 * The time the browser reports as now. Times use UTC-7, which the time zone
 * data in the bundled Chromium gives Vancouver in November 2026.
 */
export const FIXED_NOW = '2026-11-20T11:00:00-07:00'

/** Seed of the browser's Math.random while seeding and capturing. */
const RANDOM_SEED = 20261120

const MINUTE_MS = 60_000
const DAY_MS = 24 * 60 * MINUTE_MS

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
 * Status overrides. Spread one into a workflow's overrides and add the detail
 * the screenshot needs, for example
 * { ...FROZEN_STATUS.RUNNING, batchMapping: { completedPolygonCount: 4 } }.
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

/** Fixed time of each timestamp, relative to the projection's shownAt time. */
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

/** Projections that are not samples, such as those a workflow creates, show this time. */
const DEFAULT_SHOWN_AT_MS = Date.parse(FIXED_NOW)

const iso = (ms) => new Date(ms).toISOString()

/**
 * Days a projection is kept after its last update in production. The backend
 * sets expiryDate to lastUpdatedDate plus this period
 * (vdyp.projection.expiry.days). The local stack may use a shorter period, so
 * the screenshots show the production period instead.
 */
const PRODUCTION_EXPIRY_DAYS = 30

/**
 * Sets every timestamp the backend supplied to a fixed time, and the expiry to
 * the production retention period after the last update.
 */
const freezeTimestamps = (projection, shownAtMs) => {
  for (const [field, offset] of Object.entries(OFFSET_MS)) {
    if (projection[field] != null) projection[field] = iso(shownAtMs + offset)
  }
  if (projection.expiryDate != null) {
    projection.expiryDate = iso(
      shownAtMs + OFFSET_MS.lastUpdatedDate + PRODUCTION_EXPIRY_DAYS * DAY_MS,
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
  const override = overrides[projection.reportTitle] ?? {}
  const shownAtMs = override.shownAt
    ? Date.parse(override.shownAt)
    : (SHOWN_AT_MS.get(projection.reportTitle) ?? DEFAULT_SHOWN_AT_MS)
  freezeTimestamps(projection, shownAtMs)
  applyOverride(projection, override)
}

const isProjectionApi = (url) => url.pathname.startsWith('/api/v8/projection')

/**
 * Fixes the browser clock at FIXED_NOW and makes Math.random repeat the same
 * sequence on every page load. Applies to pages loaded after the call.
 *
 * @param {import('playwright-core').BrowserContext} context
 */
export const stabilizeBrowser = async (context) => {
  await context.clock.setFixedTime(new Date(FIXED_NOW))
  await context.addInitScript((seed) => {
    // Park-Miller generator: enough for repeatable identifiers, not for security.
    let state = seed % 2147483647
    Math.random = () => {
      state = (state * 16807) % 2147483647
      return (state - 1) / 2147483646
    }
  }, RANDOM_SEED)
}

/**
 * Stabilizes the browser and rewrites the projection API responses. Call it
 * before opening the page to capture.
 *
 * @param {import('playwright-core').BrowserContext} context
 * @param {{ overrides?: Record<string, object>, showSamples?: string[] }} [options]
 *   overrides: status overrides by sample title;
 *   showSamples: when set, the projection list shows only these samples
 */
export const freezeForCapture = async (context, options = {}) => {
  const overrides = options.overrides ?? {}
  const named = [...Object.keys(overrides), ...(options.showSamples ?? [])]
  const unknown = named.filter((title) => !SHOWN_AT_MS.has(title))
  if (unknown.length > 0) {
    throw new Error(`Unknown sample title(s): ${unknown.join(', ')}`)
  }
  const shown = options.showSamples ? new Set(options.showSamples) : null

  await stabilizeBrowser(context)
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
    let body = await response.json()
    if (Array.isArray(body) && shown) {
      body = body.filter(
        (item) => !isProjection(item) || shown.has(item.reportTitle),
      )
    }
    for (const item of Array.isArray(body) ? body : [body]) {
      if (isProjection(item)) freezeProjection(item, overrides)
    }
    await route.fulfill({ response, json: body })
  })
}
