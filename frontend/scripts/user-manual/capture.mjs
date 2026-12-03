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

/**
 * Ends transitions and hides ripples, so focus underlines and click effects
 * are never captured part-way through.
 */
const STILL_CSS = `
*, *::before, *::after { transition: none !important; animation: none !important; }
.v-ripple__container { display: none !important; }
`

/** How long scroll positions must stay unchanged before a capture. */
const SCROLL_SETTLE_MS = 300
const SCROLL_POLL_MS = 100

/**
 * Brings the page to rest: ends transitions and script-driven animations (such
 * as a dialog opening), waits for fonts, removes focus from the active field,
 * and waits until no scroll position changes (for example a list scrolling a
 * clicked item into view).
 */
const settlePage = async (page) => {
  await page.addStyleTag({ content: STILL_CSS })
  await page.evaluate(async () => {
    for (const animation of document.getAnimations()) {
      const timing = animation.effect?.getComputedTiming()
      if (timing && Number.isFinite(timing.endTime)) animation.finish()
      else animation.cancel()
    }
    await document.fonts.ready
  })
  await page.evaluate(() => {
    const active = document.activeElement
    // Keep focus inside an open menu, which may close when it loses focus.
    if (
      active instanceof HTMLElement &&
      !active.closest('.v-overlay--active')
    ) {
      active.blur()
    }
  })
  await page.evaluate(
    ({ settleMs, pollMs }) =>
      new Promise((resolve) => {
        const positions = () =>
          [document.scrollingElement, ...document.querySelectorAll('*')]
            .filter((el) => el && (el.scrollTop || el.scrollLeft))
            .map((el) => `${el.scrollTop},${el.scrollLeft}`)
            .join(';')
        let last = positions()
        let stableFor = 0
        const timer = setInterval(() => {
          const now = positions()
          stableFor = now === last ? stableFor + pollMs : 0
          last = now
          if (stableFor >= settleMs) {
            clearInterval(timer)
            requestAnimationFrame(() => requestAnimationFrame(resolve))
          }
        }, pollMs)
      }),
    { settleMs: SCROLL_SETTLE_MS, pollMs: SCROLL_POLL_MS },
  )
}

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

/** Replaces the header user name without waiting, for failure screenshots. */
export const hideUserName = async (page) => {
  await page.getByTestId(USER_NAME_TEST_ID).evaluateAll((elements, name) => {
    for (const element of elements) element.textContent = name
  }, SAMPLE_USER_NAME)
}

/** Marks content hidden behind an overlay while the overlay is captured. */
const BEHIND_OVERLAY_ATTRIBUTE = 'data-user-manual-hidden'

/**
 * When the element is inside a dialog or menu overlay, hides everything else
 * on the page except that overlay and its scrim. The overlay's rounded
 * corners and edges then show the scrim over a plain page, rather than page
 * content (such as a menu still closing) that differs from run to run.
 * Returns true when content was hidden.
 */
const hideBehindOverlay = (element, attribute) => {
  const overlay = element.closest('.v-overlay')
  if (!overlay) return false
  for (
    let node = overlay;
    node && node !== document.body;
    node = node.parentElement
  ) {
    for (const sibling of node.parentElement?.children ?? []) {
      if (sibling !== node) sibling.setAttribute(attribute, '')
    }
  }
  return true
}

const showBehindOverlay = (attribute) => {
  for (const element of document.querySelectorAll(`[${attribute}]`)) {
    element.removeAttribute(attribute)
  }
}

/**
 * Scrolls an element that is not in an overlay to the top of its scroll
 * containers. With a DEVICE_SCALE_FACTOR that is not a whole number, the
 * scroll position an earlier step left decides how the element's edges fall
 * on image pixels, and so the size and offset of the capture. A fixed scroll
 * position makes them the same on every run.
 */
const scrollToFixedPosition = (element) =>
  new Promise((resolve) => {
    element.scrollIntoView({
      block: 'start',
      inline: 'start',
      behavior: 'instant',
    })
    requestAnimationFrame(() => requestAnimationFrame(resolve))
  })

const captureElement = async (page, selector, options) => {
  const target = page.locator(selector).first()
  await target.waitFor({ state: 'visible', timeout: TIMEOUT.STEP_MS })
  const style = await page.addStyleTag({
    content: `${UNSTICK_HEADER_CSS}
[${BEHIND_OVERLAY_ATTRIBUTE}] { visibility: hidden !important; }`,
  })
  try {
    const inOverlay = await target.evaluate(
      hideBehindOverlay,
      BEHIND_OVERLAY_ATTRIBUTE,
    )
    if (!inOverlay) await target.evaluate(scrollToFixedPosition)
    await target.screenshot(options)
  } finally {
    await page.evaluate(showBehindOverlay, BEHIND_OVERLAY_ATTRIBUTE)
    await style.evaluate((element) => element.remove())
  }
}

/**
 * Replaces text that changes on every run, such as a measured duration, in
 * every text node on the page. Call it after the text appears and before the
 * capture. Throws when the pattern matches nothing, so a changed message is
 * noticed.
 *
 * @param {import('playwright-core').Page} page
 * @param {RegExp} pattern
 * @param {string} replacement
 */
export const replaceText = async (page, pattern, replacement) => {
  const count = await page.evaluate(
    ({ source, flags, replacement }) => {
      const regex = new RegExp(
        source,
        flags.includes('g') ? flags : `${flags}g`,
      )
      const walker = document.createTreeWalker(
        document.body,
        NodeFilter.SHOW_TEXT,
      )
      let replaced = 0
      for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        const text = node.textContent ?? ''
        regex.lastIndex = 0
        if (regex.test(text)) {
          regex.lastIndex = 0
          node.textContent = text.replace(regex, replacement)
          replaced += 1
        }
      }
      return replaced
    },
    { source: pattern.source, flags: pattern.flags, replacement },
  )
  if (count === 0) {
    throw new Error(`No text on the page matches ${pattern}.`)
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
      // Keep the extra pixels of DEVICE_SCALE_FACTOR (see config.mjs).
      scale: 'device',
      mask: (entry.masks ?? []).map((selector) => page.locator(selector)),
      maskColor: MASK_COLOR,
      timeout: TIMEOUT.STEP_MS,
    }
    try {
      // A pointer left over a tile or button can show a hover style or tooltip.
      await page.mouse.move(0, 0)
      await replaceUserName(page)
      await settlePage(page)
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
