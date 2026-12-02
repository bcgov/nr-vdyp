// Copies captured screenshots into docs/user-manual/images/ and reports which
// images are new or changed.
import { createHash } from 'node:crypto'
import { copyFileSync, existsSync, mkdirSync, readFileSync } from 'node:fs'
import path from 'node:path'

import { CAPTURE_DIR, IMAGES_DIR } from './config.mjs'

const digest = (file) =>
  createHash('sha256').update(readFileSync(file)).digest('hex')

/**
 * Copies each named capture to IMAGES_DIR. Returns the names grouped as
 * { added, changed, unchanged }. Captures are byte-for-byte repeatable, so an
 * image is "changed" only when what it shows has changed.
 */
export const publishCaptures = (names) => {
  mkdirSync(IMAGES_DIR, { recursive: true })
  const report = { added: [], changed: [], unchanged: [] }
  for (const name of [...names].sort()) {
    const source = path.join(CAPTURE_DIR, `${name}.png`)
    const destination = path.join(IMAGES_DIR, `${name}.png`)
    if (!existsSync(destination)) {
      report.added.push(name)
    } else if (digest(source) !== digest(destination)) {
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
