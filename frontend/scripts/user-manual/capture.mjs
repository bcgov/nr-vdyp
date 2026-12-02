// Captures one manual screenshot, as described by its manifest entry.
//
// Before each capture the header user name is replaced with SAMPLE_USER_NAME,
// and the capture fails if the signed-in user's name is visible anywhere else
// on the page. Masked elements are blacked out.
import { mkdirSync } from 'node:fs'
import path from 'node:path'

import { CAPTURE_DIR, SAMPLE_USER_NAME, TIMEOUT } from './config.mjs'

const USER_NAME_TEST_ID = 'header-user-name'

/** Takes the sticky page header out of the flow so it cannot cover an element. */
const UNSTICK_HEADER_CSS = '.bcds-header { position: static !important; }'

const MASK_COLOR = '#000000'

/** The signed-in user's name as first shown by each page, before replacement. */
const realNames = new WeakMap()

/**
 * Replaces the header user name and checks that the signed-in user's name is
 * not visible anywhere on the page.
 */
const replaceUserName = async (page) => {
  const nameElement = page.getByTestId(USER_NAME_TEST_ID)
  await nameElement.waitFor({ state: 'visible', timeout: TIMEOUT.STEP_MS })
  if (!realNames.has(page)) {
    realNames.set(page, ((await nameElement.textContent()) ?? '').trim())
  }
  await nameElement.evaluate((element, name) => {
    element.textContent = name
  }, SAMPLE_USER_NAME)

  const realName = realNames.get(page)
  if (realName !== '' && realName !== SAMPLE_USER_NAME) {
    const visible = await page.evaluate(
      (name) => document.body.innerText.includes(name),
      realName,
    )
    if (visible) {
      throw new Error(
        "the signed-in user's name is visible on the page; add a mask for it",
      )
    }
  }
}

const captureElement = async (page, selector, options) => {
  const target = page.locator(selector).first()
  await target.waitFor({ state: 'visible', timeout: TIMEOUT.STEP_MS })
  const style = await page.addStyleTag({ content: UNSTICK_HEADER_CSS })
  try {
    await target.screenshot(options)
  } finally {
    await style.evaluate((element) => element.remove())
  }
}

/**
 * Returns capture(name) for one workflow. Each call captures the manifest
 * entry with that name to CAPTURE_DIR/<name>.png and records it in `captured`.
 * Errors name the screenshot.
 *
 * @param {{ page: import('playwright-core').Page, manifest: { byName: Map<string, object> }, workflow: string, captured: Set<string> }} options
 */
export const createCapture =
  ({ page, manifest, workflow, captured }) =>
  async (name) => {
    const entry = manifest.byName.get(name)
    if (!entry) {
      throw new Error(
        `Screenshot "${name}" is not in docs/user-manual/screenshots.json.`,
      )
    }
    if (entry.workflow !== workflow) {
      throw new Error(
        `Screenshot "${name}" belongs to workflow "${entry.workflow}", not "${workflow}".`,
      )
    }
    mkdirSync(CAPTURE_DIR, { recursive: true })
    const options = {
      path: path.join(CAPTURE_DIR, `${name}.png`),
      animations: 'disabled',
      caret: 'hide',
      scale: 'css',
      mask: (entry.masks ?? []).map((selector) => page.locator(selector)),
      maskColor: MASK_COLOR,
      timeout: TIMEOUT.STEP_MS,
    }
    try {
      await replaceUserName(page)
      if (entry.target.area === 'viewport') {
        await page.screenshot(options)
      } else {
        await captureElement(page, entry.target.selector, options)
      }
    } catch (error) {
      throw new Error(`Screenshot "${name}": ${error.message}`)
    }
    captured.add(name)
  }
