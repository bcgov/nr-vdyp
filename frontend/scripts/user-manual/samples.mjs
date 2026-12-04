// Checks on the sample projections, shared by seeding and capture.
import { listMyProjections, statusCodeOf } from './api.mjs'
import { SEED_PROJECTIONS, SEED_TITLES } from './seed-data.mjs'

/** Returns the statuses of the projections whose title is the sample's title. */
const statusesOf = (projections, seed) =>
  projections
    .filter((projection) => projection.reportTitle === seed.title)
    .map(statusCodeOf)

/**
 * Returns true when the sample exists exactly once, in its expected status.
 *
 * @param {object[]} projections the signed-in user's projections
 * @param {object} seed an entry of SEED_PROJECTIONS
 */
export const isSampleReady = (projections, seed) => {
  const statuses = statusesOf(projections, seed)
  return statuses.length === 1 && statuses[0] === seed.expectedStatus
}

/**
 * Compares the signed-in user's projections with the seed set. Returns
 * { problems, otherCount }: problems lists each sample that is missing,
 * duplicated or in an unexpected status; otherCount counts projections that
 * are not samples and would also appear in screenshots.
 */
export const checkSamples = async (page) => {
  const projections = await listMyProjections(page)
  const problems = SEED_PROJECTIONS.filter(
    (seed) => !isSampleReady(projections, seed),
  ).map(
    (seed) =>
      `"${seed.title}": expected one ${seed.expectedStatus}, found [${statusesOf(projections, seed).join(', ')}]`,
  )
  const otherCount = projections.filter(
    (projection) => !SEED_TITLES.has(projection.reportTitle),
  ).length
  return { problems, otherCount }
}
