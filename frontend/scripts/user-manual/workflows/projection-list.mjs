// Workflow: the My Projections page with the samples as seeded.
//
// Each workflow script exports a default function that receives the signed-in
// page, already on the projection list with fixed times, and capture(name).
// It may also export:
// - overrides: status overrides by sample title (see freeze.mjs);
// - showSamples: the only sample titles the list shows (an empty list: []).
// The runner deletes any projection a workflow creates.
import { SAMPLE } from '../seed-data.mjs'
import { waitForRow } from '../ui.mjs'

export default async ({ page, capture }) => {
  await waitForRow(page, SAMPLE.DRAFT_UPLOAD)
  await capture('projection-list')
}
