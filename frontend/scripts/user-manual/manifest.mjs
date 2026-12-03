// Reads and checks docs/user-manual/screenshots.json.
//
// The checks follow docs/user-manual/screenshots.schema.json, so the capture
// needs no JSON Schema library.
import { readFileSync } from 'node:fs'

import { MANIFEST_PATH } from './config.mjs'

const SLUG = /^[a-z0-9]+(-[a-z0-9]+)*$/
/** A chapter file name, numbered in reading order: 03-managing-projections.md. */
const CHAPTER = /^\d\d-[a-z0-9]+(-[a-z0-9]+)*\.md$/
const ENTRY_KEYS = new Set([
  'name',
  'workflow',
  'chapter',
  'description',
  'target',
  'masks',
])

const isNonEmptyString = (value) =>
  typeof value === 'string' && value.trim() !== ''

const checkTarget = (target) => {
  if (target === null || typeof target !== 'object') {
    return 'target must be an object'
  }
  const keys = Object.keys(target)
  if (keys.length !== 1) {
    return 'target must have exactly one of "area" or "selector"'
  }
  if (keys[0] === 'area') {
    return target.area === 'viewport' ? null : 'target.area must be "viewport"'
  }
  if (keys[0] === 'selector') {
    return isNonEmptyString(target.selector)
      ? null
      : 'target.selector must be a non-empty string'
  }
  return `target has an unknown property "${keys[0]}"`
}

const checkEntry = (entry) => {
  const problems = []
  for (const key of Object.keys(entry)) {
    if (!ENTRY_KEYS.has(key)) problems.push(`unknown property "${key}"`)
  }
  if (!SLUG.test(entry.name ?? ''))
    problems.push('name must be a lower-case slug')
  if (!SLUG.test(entry.workflow ?? '')) {
    problems.push('workflow must be a lower-case slug')
  }
  if (!CHAPTER.test(entry.chapter ?? '')) {
    problems.push(
      'chapter must be a chapter file name such as 03-managing-projections.md',
    )
  }
  if (!isNonEmptyString(entry.description)) {
    problems.push('description must be a non-empty string')
  }
  const targetProblem = checkTarget(entry.target)
  if (targetProblem) problems.push(targetProblem)
  if (
    entry.masks !== undefined &&
    !(Array.isArray(entry.masks) && entry.masks.every(isNonEmptyString))
  ) {
    problems.push('masks must be a list of non-empty selectors')
  }
  return problems
}

/**
 * Loads the manifest. Returns { entries, byName }, or throws an error that
 * lists every problem found.
 */
export const loadManifest = () => {
  const manifest = JSON.parse(readFileSync(MANIFEST_PATH, 'utf8'))
  if (!Array.isArray(manifest.screenshots)) {
    throw new Error(`${MANIFEST_PATH}: "screenshots" must be a list.`)
  }
  const problems = []
  const byName = new Map()
  manifest.screenshots.forEach((entry, index) => {
    const label = `screenshots[${index}]${entry?.name ? ` "${entry.name}"` : ''}`
    if (entry === null || typeof entry !== 'object') {
      problems.push(`${label}: must be an object`)
      return
    }
    for (const problem of checkEntry(entry)) {
      problems.push(`${label}: ${problem}`)
    }
    if (byName.has(entry.name)) {
      problems.push(`${label}: the name is used more than once`)
    }
    byName.set(entry.name, entry)
  })
  if (problems.length > 0) {
    throw new Error(
      `${MANIFEST_PATH} is not valid:\n  ${problems.join('\n  ')}`,
    )
  }
  return { entries: manifest.screenshots, byName }
}
