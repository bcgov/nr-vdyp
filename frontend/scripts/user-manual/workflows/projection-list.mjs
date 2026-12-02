// Workflow: the My Projections page.
//
// Each workflow script exports a default function that receives the signed-in
// page, already on the projection list with fixed times, and capture(name).
// It may export `overrides` (see freeze.mjs) to show samples in other statuses.

/** Status overrides by sample title for this workflow. */
export const overrides = {}

export default async ({ page, capture }) => {
  await page.getByRole('row', { name: /Sample Draft: File Upload/ }).waitFor()
  await capture('projection-list')
}
