// Seeds the sample projections for the user manual screenshots (VDYP-1511).
//
//   cd frontend
//   npm run docs:seed                                delete the samples, then create them again
//   node scripts/user-manual/seed.mjs --missing      create only the samples that are not ready
//   node scripts/user-manual/seed.mjs --clean        only delete the samples
//
// Pass options to node directly: Windows PowerShell drops the `--` in
// `npm run ... -- --option`.
//
// Runs against the local stack with the session saved by `npm run docs:login`.
// Only the signed-in user's projections whose title matches a sample title
// exactly are deleted. Each sample is created through the user interface;
// the projections run at the same time, and the seeding waits for them all at
// the end. Set USER_MANUAL_HEADED=1 to watch the browser.
//
// --missing keeps each sample that exists once in its expected status, and
// deletes and creates again only the others. After rebuilding vdyp-backend or
// vdyp-batch, seed without it, so that the current code runs every sample.
import { setTimeout as delay } from 'node:timers/promises'
import { parseArgs } from 'node:util'

import { chromium } from 'playwright-core'

import { deleteProjection, listMyProjections, statusCodeOf } from './api.mjs'
import { newSignedInContext } from './auth.mjs'
import { TIMEOUT, isHeaded } from './config.mjs'
import { stabilizeBrowser } from './freeze.mjs'
import { checkSamples, isSampleReady } from './samples.mjs'
import { METHOD, SEED_PROJECTIONS, SEED_STATE } from './seed-data.mjs'
import {
  attachInputFiles,
  confirmMinimumDbh,
  confirmStandInformation,
  fillReportDetails,
  fillReportSettings,
  fillSiteInformation,
  fillSpeciesInformation,
  openProjectionList,
  startNewProjection,
  startRun,
} from './ui.mjs'

const { values: options } = parseArgs({
  options: {
    clean: { type: 'boolean', default: false },
    missing: { type: 'boolean', default: false },
  },
})

/** How often the run statuses are read while waiting. */
const POLL_MS = 3_000

/** Statuses a run ends in. */
const FINISHED = new Set(['READY', 'FAILED'])

/**
 * Deletes every projection of the signed-in user whose title is the title of
 * one of the given samples.
 */
const deleteSamples = async (page, seeds) => {
  const titles = new Set(seeds.map((seed) => seed.title))
  const samples = (await listMyProjections(page)).filter((projection) =>
    titles.has(projection.reportTitle),
  )
  for (const projection of samples) {
    await deleteProjection(page, projection)
  }
  console.log(`Deleted ${samples.length} earlier sample projection(s).`)
}

/** Returns the status code of each of the user's projections, by title. */
const statusesByTitle = async (page) =>
  new Map(
    (await listMyProjections(page)).map((projection) => [
      projection.reportTitle,
      statusCodeOf(projection),
    ]),
  )

/**
 * Reads the statuses until `done` accepts them, and returns them. Throws when
 * that takes longer than timeoutMs.
 */
const waitForStatuses = async (page, done, timeoutMs, what) => {
  const deadline = Date.now() + timeoutMs
  for (;;) {
    const statuses = await statusesByTitle(page)
    if (done(statuses)) return statuses
    if (Date.now() > deadline) {
      throw new Error(`Timed out waiting for ${what}.`)
    }
    await delay(POLL_MS)
  }
}

const enterFileUpload = async (page, seed) => {
  await confirmMinimumDbh(page)
  if (seed.state === SEED_STATE.RUN) {
    await attachInputFiles(page, seed.files)
  }
}

const enterManualInput = async (page, seed) => {
  await fillSpeciesInformation(page, seed.stand)
  if (seed.state === SEED_STATE.RUN) {
    await fillSiteInformation(page, seed.stand)
    await confirmStandInformation(page)
    await fillReportSettings(page, seed.ages)
  }
}

/**
 * Creates one sample projection through the user interface. A sample that
 * runs is started, and left to run while the next sample is created.
 */
const createSample = async (page, seed) => {
  await openProjectionList(page)
  await startNewProjection(page, seed.method)
  await fillReportDetails(page, seed)
  if (seed.method === METHOD.FILE_UPLOAD) {
    await enterFileUpload(page, seed)
  } else {
    await enterManualInput(page, seed)
  }
  if (seed.state === SEED_STATE.RUN) {
    await startRun(page)
    await waitForStatuses(
      page,
      (statuses) => (statuses.get(seed.title) ?? 'DRAFT') !== 'DRAFT',
      TIMEOUT.STEP_MS,
      `"${seed.title}" to start running`,
    )
    console.log(`Started "${seed.title}".`)
  } else {
    console.log(`Saved "${seed.title}" as a draft.`)
  }
}

/** Waits until every started run has finished, and reports each outcome. */
const waitForRuns = async (page, seeds) => {
  const running = seeds.filter((seed) => seed.state === SEED_STATE.RUN)
  if (running.length === 0) return
  console.log(`Waiting for ${running.length} run(s) to finish.`)
  const statuses = await waitForStatuses(
    page,
    (current) => running.every((seed) => FINISHED.has(current.get(seed.title))),
    TIMEOUT.RUN_MS,
    'the sample projections to finish running',
  )
  for (const seed of running) {
    const outcome = statuses.get(seed.title) === 'READY' ? 'complete' : 'failed'
    console.log(`Ran "${seed.title}": ${outcome}.`)
  }
}

/**
 * Checks that each sample exists once with its expected status, and reports
 * other projections, which would also appear in the screenshots.
 */
const verifySamples = async (page) => {
  const { problems, otherCount } = await checkSamples(page)
  if (otherCount > 0) {
    console.warn(
      `Warning: ${otherCount} other projection(s) belong to this user and will appear in screenshots.`,
    )
  }
  if (problems.length > 0) {
    throw new Error(
      `Seeding did not produce the expected projections:\n  ${problems.join('\n  ')}`,
    )
  }
  console.log(`Verified ${SEED_PROJECTIONS.length} sample projection(s).`)
}

/** Returns the samples to create: all of them, or with --missing those not ready. */
const selectSeeds = async (page) => {
  if (!options.missing) return SEED_PROJECTIONS
  const projections = await listMyProjections(page)
  const seeds = SEED_PROJECTIONS.filter(
    (seed) => !isSampleReady(projections, seed),
  )
  console.log(
    `${SEED_PROJECTIONS.length - seeds.length} of ${SEED_PROJECTIONS.length} sample projection(s) are ready and kept.`,
  )
  return seeds
}

const browser = await chromium.launch({ headless: !isHeaded() })
try {
  const { context, page } = await newSignedInContext(browser)
  try {
    // Values the application generates from the clock and Math.random, such
    // as the Manual Input polygon number, then repeat on every seeding run.
    // Each sample starts from a fresh page load, so it gets the same values
    // whether or not the other samples are created in the same run.
    await stabilizeBrowser(context)
    if (options.clean) {
      await deleteSamples(page, SEED_PROJECTIONS)
    } else {
      const seeds = await selectSeeds(page)
      await deleteSamples(page, seeds)
      for (const seed of seeds) {
        await createSample(page, seed)
      }
      await waitForRuns(page, seeds)
      await openProjectionList(page)
      await verifySamples(page)
    }
  } finally {
    await context.close()
  }
} catch (error) {
  console.error(`Seeding failed: ${error.message}`)
  process.exitCode = 1
} finally {
  await browser.close()
}
