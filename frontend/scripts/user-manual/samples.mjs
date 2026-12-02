// Checks on the sample projections, shared by seeding and capture.
import { listMyProjections, statusCodeOf } from './api.mjs'
import { SEED_PROJECTIONS, SEED_TITLES } from './seed-data.mjs'

/**
 * Compares the signed-in user's projections with the seed set. Returns
 * { problems, otherCount }: problems lists each sample that is missing,
 * duplicated or in an unexpected status; otherCount counts projections that
 * are not samples and would also appear in screenshots.
 */
export const checkSamples = async (page) => {
  const projections = await listMyProjections(page)
  const problems = []
  for (const seed of SEED_PROJECTIONS) {
    const statuses = projections
      .filter((projection) => projection.reportTitle === seed.title)
      .map(statusCodeOf)
    if (statuses.length !== 1 || statuses[0] !== seed.expectedStatus) {
      problems.push(
        `"${seed.title}": expected one ${seed.expectedStatus}, found [${statuses.join(', ')}]`,
      )
    }
  }
  const otherCount = projections.filter(
    (projection) => !SEED_TITLES.has(projection.reportTitle),
  ).length
  return { problems, otherCount }
}
