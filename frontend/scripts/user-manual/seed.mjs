// Seeds the sample projections for the user manual screenshots (VDYP-1511).
//
//   cd frontend
//   npm run docs:seed              delete earlier samples, then create them again
//   npm run docs:seed -- --clean   only delete the samples
//
// Runs against the local stack with the session saved by `npm run docs:login`.
// Only the signed-in user's projections whose title matches a sample title
// exactly are deleted. Set USER_MANUAL_HEADED=1 to watch the browser.
import { chromium } from 'playwright-core'

import { deleteProjection, listMyProjections, statusCodeOf } from './api.mjs'
import { newSignedInContext } from './auth.mjs'
import { isHeaded } from './config.mjs'
import {
  METHOD,
  SEED_PROJECTIONS,
  SEED_STATE,
  SEED_TITLES,
} from './seed-data.mjs'
import {
  attachInputFiles,
  confirmMinimumDbh,
  confirmStandInformation,
  fillReportDetails,
  fillReportSettings,
  fillSiteInformation,
  fillSpeciesInformation,
  openProjectionList,
  runProjection,
  startNewProjection,
} from './ui.mjs'

const cleanOnly = process.argv.includes('--clean')

/** Deletes every projection of the signed-in user whose title is a sample title. */
const deleteSamples = async (page) => {
  const samples = (await listMyProjections(page)).filter((projection) =>
    SEED_TITLES.has(projection.reportTitle),
  )
  for (const projection of samples) {
    await deleteProjection(page, projection)
  }
  console.log(`Deleted ${samples.length} earlier sample projection(s).`)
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

/** Creates one sample projection through the user interface. */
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
    const outcome = await runProjection(page)
    console.log(`Ran "${seed.title}": ${outcome}.`)
  } else {
    console.log(`Saved "${seed.title}" as a draft.`)
  }
}

/**
 * Checks that each sample exists once with its expected status, and reports
 * other projections, which would also appear in the screenshots.
 */
const verifySamples = async (page) => {
  const projections = await listMyProjections(page)
  const problems = []
  for (const seed of SEED_PROJECTIONS) {
    const matches = projections.filter((p) => p.reportTitle === seed.title)
    const statuses = matches.map(statusCodeOf)
    if (matches.length !== 1 || statuses[0] !== seed.expectedStatus) {
      problems.push(
        `"${seed.title}": expected one ${seed.expectedStatus}, found [${statuses.join(', ')}]`,
      )
    }
  }
  const others = projections.filter((p) => !SEED_TITLES.has(p.reportTitle))
  if (others.length > 0) {
    console.warn(
      `Warning: ${others.length} other projection(s) belong to this user and will appear in screenshots.`,
    )
  }
  if (problems.length > 0) {
    throw new Error(
      `Seeding did not produce the expected projections:\n  ${problems.join('\n  ')}`,
    )
  }
  console.log(`Verified ${SEED_PROJECTIONS.length} sample projection(s).`)
}

const browser = await chromium.launch({ headless: !isHeaded() })
try {
  const { context, page } = await newSignedInContext(browser)
  try {
    await deleteSamples(page)
    if (!cleanOnly) {
      for (const seed of SEED_PROJECTIONS) {
        await createSample(page, seed)
      }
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
