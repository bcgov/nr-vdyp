// Checks that the manifest, the images and the chapters agree.
import { existsSync, readdirSync, readFileSync } from 'node:fs'
import path from 'node:path'

import { IMAGES_DIR, MANUAL_DIR, WORKFLOW_DIR } from './config.mjs'

/** Matches Markdown image references to images/<file>. */
const IMAGE_REFERENCE = /!\[[^\]]*\]\(\s*(?:\.\/)?images\/([^)\s]+)\s*\)/g

const listFiles = (dir, extension) =>
  existsSync(dir)
    ? readdirSync(dir).filter((file) => file.endsWith(extension))
    : []

const chapterImageReferences = () => {
  const references = []
  for (const chapter of listFiles(MANUAL_DIR, '.md')) {
    const text = readFileSync(path.join(MANUAL_DIR, chapter), 'utf8')
    for (const match of text.matchAll(IMAGE_REFERENCE)) {
      references.push({ chapter, image: match[1] })
    }
  }
  return references
}

/**
 * Returns a list of problems, empty when everything agrees:
 * - every manifest entry has a workflow script;
 * - every manifest entry of the workflows that ran was captured in this run;
 * - every manifest entry has its image in images/;
 * - every image a chapter uses is in the manifest;
 * - every image in images/ is in the manifest (no orphans).
 *
 * @param {{ entries: object[] }} manifest
 * @param {{ workflowsRun?: Set<string>, captured?: Set<string> }} [run] omit to check the files only
 */
export const checkCoverage = (manifest, run = {}) => {
  const problems = []
  const manifestImages = new Set(manifest.entries.map((e) => `${e.name}.png`))
  const workflowScripts = new Set(
    listFiles(WORKFLOW_DIR, '.mjs').map((file) => file.replace(/\.mjs$/, '')),
  )
  const images = new Set(listFiles(IMAGES_DIR, '.png'))

  for (const entry of manifest.entries) {
    if (!workflowScripts.has(entry.workflow)) {
      problems.push(
        `"${entry.name}": no workflow script workflows/${entry.workflow}.mjs`,
      )
    }
    if (
      run.workflowsRun?.has(entry.workflow) &&
      !run.captured?.has(entry.name)
    ) {
      problems.push(
        `"${entry.name}": workflow "${entry.workflow}" ran but did not capture it`,
      )
    }
    if (!images.has(`${entry.name}.png`)) {
      problems.push(`"${entry.name}": images/${entry.name}.png does not exist`)
    }
  }
  for (const { chapter, image } of chapterImageReferences()) {
    if (!manifestImages.has(image)) {
      problems.push(`${chapter}: images/${image} is not in the manifest`)
    }
  }
  for (const image of images) {
    if (!manifestImages.has(image)) {
      problems.push(`images/${image} is not in the manifest (orphan image)`)
    }
  }
  return problems
}
