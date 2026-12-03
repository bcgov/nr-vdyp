// Workflow: the My Projections page before any projection exists.

/** The list shows none of the samples. */
export const showSamples = []

export default async ({ page, capture }) => {
  await page
    .getByText('Showing 0')
    .or(page.getByText(/no projections/i))
    .first()
    .waitFor()
  await capture('projection-list-empty')
}
