// Captures the user manual screenshots.
//
//   cd frontend
//   npm run docs:screenshots          capture every workflow
//   npm run docs:screenshots:check    only check manifest, images and chapters
//   node scripts/user-manual/screenshots.mjs --workflow projection-list
//                                     capture one workflow (repeatable)
//
// Pass options to node directly: Windows PowerShell drops the `--` in
// `npm run ... -- --option`.
//
// Signs in with the saved session (see `npm run docs:login`), checks the local
// UI settings and the sample projections (`npm run docs:seed`), runs each
// workflow script in workflows/ with fixed times, copies the captures to
// docs/user-manual/images/, reports new and changed images, and checks that
// the manifest, images and chapters agree. Exits with code 1 on any problem.
import { existsSync, readdirSync, rmSync } from 'node:fs'
import path from 'node:path'
import { pathToFileURL } from 'node:url'
import { parseArgs } from 'node:util'

import { chromium } from 'playwright-core'

import { deleteProjection, listMyProjections } from './api.mjs'
import { newSignedInContext } from './auth.mjs'
import { createCapture, hideUserName } from './capture.mjs'
import {
  CAPTURE_DIR,
  REQUIRED_UI_SETTINGS,
  WORKFLOW_DIR,
  isHeaded,
} from './config.mjs'
import { checkCoverage } from './coverage.mjs'
import { freezeForCapture } from './freeze.mjs'
import { loadManifest } from './manifest.mjs'
import { printPublishReport, publishCaptures } from './publish.mjs'
import { checkSamples } from './samples.mjs'
import { openProjectionList } from './ui.mjs'

const { values: options } = parseArgs({
  options: {
    workflow: { type: 'string', multiple: true },
    check: { type: 'boolean', default: false },
  },
})

/** Returns the workflow names to run, in file name order. */
const selectWorkflows = (requested) => {
  const available = readdirSync(WORKFLOW_DIR)
    .filter((file) => file.endsWith('.mjs'))
    .map((file) => file.replace(/\.mjs$/, ''))
    .sort()
  if (!requested) return available
  const unknown = requested.filter((name) => !available.includes(name))
  if (unknown.length > 0) {
    throw new Error(
      `Unknown workflow(s): ${unknown.join(', ')}. Available: ${available.join(', ')}.`,
    )
  }
  return available.filter((name) => requested.includes(name))
}

/** Fails unless the UI container serves the settings the screenshots need. */
const checkUiSettings = async (page) => {
  const config = await page.evaluate(() => window.config ?? {})
  const wrong = Object.entries(REQUIRED_UI_SETTINGS).filter(
    ([key, value]) => String(config[key]) !== value,
  )
  if (wrong.length > 0) {
    throw new Error(
      `The UI container needs ${wrong.map(([k, v]) => `${k}=${v}`).join(', ')}. ` +
        'Start vdyp-ui with docker-compose.user-manual.yml.',
    )
  }
}

/** Checks the UI settings and the sample projections before capturing. */
const checkPreconditions = async (browser) => {
  const { context, page } = await newSignedInContext(browser)
  try {
    await checkUiSettings(page)
    const { problems, otherCount } = await checkSamples(page)
    if (otherCount > 0) {
      problems.push(
        `${otherCount} projection(s) that are not samples would appear in screenshots; delete them first`,
      )
    }
    if (problems.length > 0) {
      throw new Error(
        `The sample projections are not ready (run npm run docs:seed):\n  ${problems.join('\n  ')}`,
      )
    }
  } finally {
    await context.close()
  }
}

/** Runs one workflow script in a fresh, frozen browser context. */
const runWorkflow = async (browser, manifest, workflow, captured) => {
  const module = await import(
    pathToFileURL(path.join(WORKFLOW_DIR, `${workflow}.mjs`)).href
  )
  const { context, page } = await newSignedInContext(browser)
  try {
    await freezeForCapture(context, {
      overrides: module.overrides,
      showSamples: module.showSamples,
    })
    await openProjectionList(page)
    const before = new Set(
      (await listMyProjections(page)).map((p) => p.projectionGUID),
    )
    try {
      const capture = createCapture({ page, manifest, workflow, captured })
      await module.default({ page, capture })
    } catch (error) {
      const failurePath = path.join(CAPTURE_DIR, `failure-${workflow}.png`)
      await hideUserName(page).catch(() => {})
      await page.screenshot({ path: failurePath }).catch(() => {})
      throw new Error(
        `Workflow "${workflow}": ${error.message}\n  Page at failure: ${failurePath}`,
      )
    } finally {
      await deleteCreatedProjections(page, before, workflow)
    }
  } finally {
    await context.close()
  }
  console.log(`Captured workflow "${workflow}".`)
}

/**
 * Deletes projections a workflow created, such as the draft a New Projection
 * workflow leaves, so the next workflow starts from the samples only. The
 * preconditions guarantee that only samples existed before the workflow ran.
 */
const deleteCreatedProjections = async (page, before, workflow) => {
  const created = (await listMyProjections(page)).filter(
    (projection) => !before.has(projection.projectionGUID),
  )
  for (const projection of created) {
    await deleteProjection(page, projection)
  }
  if (created.length > 0) {
    console.log(
      `Deleted ${created.length} projection(s) created by workflow "${workflow}".`,
    )
  }
}

const removeStaleCaptures = (manifest, workflows) => {
  for (const entry of manifest.entries) {
    const file = path.join(CAPTURE_DIR, `${entry.name}.png`)
    if (workflows.includes(entry.workflow) && existsSync(file)) rmSync(file)
  }
}

const reportProblems = (problems) => {
  if (problems.length === 0) {
    console.log('Manifest, images and chapters agree.')
    return
  }
  console.error(`Coverage check failed:\n  ${problems.join('\n  ')}`)
  process.exitCode = 1
}

const captureAll = async (manifest) => {
  const workflows = selectWorkflows(options.workflow)
  removeStaleCaptures(manifest, workflows)
  const captured = new Set()
  const browser = await chromium.launch({ headless: !isHeaded() })
  try {
    await checkPreconditions(browser)
    for (const workflow of workflows) {
      await runWorkflow(browser, manifest, workflow, captured)
    }
    printPublishReport(await publishCaptures(captured, browser))
  } finally {
    await browser.close()
  }
  reportProblems(
    checkCoverage(manifest, { workflowsRun: new Set(workflows), captured }),
  )
}

try {
  const manifest = loadManifest()
  if (options.check) {
    reportProblems(checkCoverage(manifest))
  } else {
    await captureAll(manifest)
  }
} catch (error) {
  console.error(`Screenshot capture failed: ${error.message}`)
  process.exitCode = 1
}
