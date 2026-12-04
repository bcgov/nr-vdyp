// Copies captured screenshots into docs/user-manual/images/ and reports which
// images are new or changed.
import { createHash } from 'node:crypto'
import { copyFileSync, existsSync, mkdirSync, readFileSync } from 'node:fs'
import path from 'node:path'

import { CAPTURE_DIR, DEVICE_SCALE_FACTOR, IMAGES_DIR } from './config.mjs'

/**
 * Limits on the difference between two captures of an unchanged screen.
 * Differences are in colour levels (0 to 255) per colour channel.
 *
 * Chromium can draw the anti-aliased edges of field outlines and icon glyphs
 * slightly differently from run to run: most such pixels differ by one level,
 * and a few icon edge pixels by up to about 20. A change a reader could see,
 * such as different text, a value, a colour or a layout, differs by far more
 * than EDGE_LEVELS somewhere, or in far more than EDGE_PIXELS pixels.
 */
const UNCHANGED = Object.freeze({
  /** Any number of pixels may differ by up to this many levels. */
  NOISE_LEVELS: 2,
  /** No pixel may differ by more than this many levels. */
  EDGE_LEVELS: 32,
  /**
   * At most this many image pixels may differ by more than NOISE_LEVELS: 100
   * CSS pixels, which cover DEVICE_SCALE_FACTOR squared image pixels each.
   */
  EDGE_PIXELS: Math.ceil(100 * DEVICE_SCALE_FACTOR ** 2),
})

const digest = (file) =>
  createHash('sha256').update(readFileSync(file)).digest('hex')

const dataUrl = (file) =>
  `data:image/png;base64,${readFileSync(file).toString('base64')}`

/**
 * Returns true when two PNG images show the same screen within the UNCHANGED
 * limits. Images of different sizes are never the same. The images are decoded
 * in the browser.
 *
 * @param {import('playwright-core').Browser} browser
 */
const showSameScreen = async (browser, fileA, fileB) => {
  const page = await browser.newPage()
  try {
    return await page.evaluate(
      async ([a, b, limits]) => {
        const load = (source) =>
          new Promise((resolve, reject) => {
            const image = new Image()
            image.onload = () => resolve(image)
            image.onerror = () => reject(new Error('An image did not load.'))
            image.src = source
          })
        const [imageA, imageB] = await Promise.all([load(a), load(b)])
        if (imageA.width !== imageB.width || imageA.height !== imageB.height) {
          return false
        }
        const pixels = (image) => {
          const canvas = document.createElement('canvas')
          canvas.width = image.width
          canvas.height = image.height
          const context = canvas.getContext('2d')
          context.drawImage(image, 0, 0)
          return context.getImageData(0, 0, image.width, image.height).data
        }
        const pixelsA = pixels(imageA)
        const pixelsB = pixels(imageB)
        let edgePixels = 0
        for (let i = 0; i < pixelsA.length; i += 4) {
          let largest = 0
          for (let channel = 0; channel < 4; channel += 1) {
            largest = Math.max(
              largest,
              Math.abs(pixelsA[i + channel] - pixelsB[i + channel]),
            )
          }
          if (largest > limits.EDGE_LEVELS) return false
          if (largest > limits.NOISE_LEVELS) edgePixels += 1
        }
        return edgePixels <= limits.EDGE_PIXELS
      },
      [dataUrl(fileA), dataUrl(fileB), UNCHANGED],
    )
  } finally {
    await page.close()
  }
}

/**
 * Copies each named capture to IMAGES_DIR. Returns the names grouped as
 * { added, changed, unchanged }. A capture that differs from the existing
 * image only within the UNCHANGED limits is "unchanged" and is not copied, so
 * the image file changes only when what it shows has changed.
 *
 * @param {Iterable<string>} names
 * @param {import('playwright-core').Browser} browser used to compare images
 */
export const publishCaptures = async (names, browser) => {
  mkdirSync(IMAGES_DIR, { recursive: true })
  const report = { added: [], changed: [], unchanged: [] }
  for (const name of [...names].sort()) {
    const source = path.join(CAPTURE_DIR, `${name}.png`)
    const destination = path.join(IMAGES_DIR, `${name}.png`)
    if (!existsSync(destination)) {
      report.added.push(name)
    } else if (
      digest(source) !== digest(destination) &&
      !(await showSameScreen(browser, source, destination))
    ) {
      report.changed.push(name)
    } else {
      report.unchanged.push(name)
      continue
    }
    copyFileSync(source, destination)
  }
  return report
}

export const printPublishReport = (report) => {
  console.log(
    `Images: ${report.added.length} new, ${report.changed.length} changed, ${report.unchanged.length} unchanged.`,
  )
  for (const name of report.added) console.log(`  new      images/${name}.png`)
  for (const name of report.changed)
    console.log(`  changed  images/${name}.png`)
}
