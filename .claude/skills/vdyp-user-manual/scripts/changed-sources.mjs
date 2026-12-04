// Lists the sources that changed since the manual was last checked, for the
// refresh operation in SKILL.md (steps 1, 2, 3 and 5). It finds the baseline,
// lists the changed paths (commits since the baseline and the working tree),
// matches them against the source tables in references/sources.md, and prints
// the affected chapters, whether the screenshots need capturing again (and
// which workflows), and the open items whose evidence names a changed file.
// It runs git, but changes nothing.
// Usage (from the repository root):
//   node .claude/skills/vdyp-user-manual/scripts/changed-sources.mjs [baseline]
import { execFileSync } from 'node:child_process'
import { existsSync, readFileSync } from 'node:fs'
import path from 'node:path'

import { captureReason } from '../../../../frontend/scripts/user-manual/stack.mjs'

const MANUAL = 'docs/user-manual'
const STATE = `${MANUAL}/manual-state.json`
const SOURCES = '.claude/skills/vdyp-user-manual/references/sources.md'
const OPEN_ITEMS = `${MANUAL}/open-items.md`
const GLOSSARY = 'docs/domain/glossary.md'

const git = (...args) => execFileSync('git', args, { encoding: 'utf8' }).trim()
const isAncestor = (commit) => {
  try {
    execFileSync('git', ['merge-base', '--is-ancestor', commit, 'HEAD'], {
      stdio: 'ignore',
    })
    return true
  } catch {
    return false
  }
}

// Step 1: the baseline.
let baseline = process.argv[2]
let baselineNote = 'given on the command line'
if (!baseline) {
  if (!existsSync(STATE)) {
    console.log(`No ${STATE}: every chapter is affected.`)
    process.exit(0)
  }
  baseline = JSON.parse(readFileSync(STATE, 'utf8')).sourceCommit
  baselineNote = `sourceCommit in ${STATE}`
}
if (!isAncestor(baseline)) {
  const fallback = git('log', '-1', '--format=%H', '--', STATE)
  console.log(
    `${baseline} is not an ancestor of HEAD; using the last commit that changed ${STATE}.`,
  )
  baseline = fallback
  baselineNote = `last commit that changed ${STATE}`
}
console.log(`Baseline: ${baseline} (${baselineNote})`)
console.log(`HEAD:     ${git('rev-parse', 'HEAD')}`)

// Step 2: the changed paths, committed and in the working tree.
const committed = git('diff', '--name-only', baseline, 'HEAD').split('\n')
const working = git('status', '--porcelain', '--untracked-files=all')
  .split('\n')
  .map((line) =>
    line
      .slice(3)
      .replace(/^.* -> /, '')
      .replace(/^"|"$/g, ''),
  )
const changed = [...new Set([...committed, ...working])].filter(Boolean).sort()

// The source entries: every code-formatted path in the first column of a table
// row, with the Chapters column of that row.
const entries = []
for (const row of readFileSync(SOURCES, 'utf8').split('\n')) {
  if (!row.startsWith('| `')) continue
  const cells = row.split('|').map((cell) => cell.trim())
  const chapters = cells[cells.length - 2]
  for (const match of cells[1].matchAll(/`([^`]+)`/g)) {
    if (!/\s/.test(match[1])) entries.push({ source: match[1], chapters })
  }
}
const matches = (file, source) => {
  if (source.endsWith('/')) return file.startsWith(source)
  if (source.includes('/')) return file === source
  return path.posix.basename(file) === source
}

const affected = new Set()
const lines = []
for (const file of changed) {
  const hits = entries.filter((entry) => matches(file, entry.source))
  if (file === GLOSSARY) hits.push({ source: GLOSSARY, chapters: '09, All' })
  for (const hit of hits) {
    hit.chapters.split(',').forEach((chapter) => affected.add(chapter.trim()))
  }
  if (hits.length) {
    const sources = [
      ...new Set(hits.map((hit) => `${hit.source} (${hit.chapters})`)),
    ]
    lines.push(`  ${file}\n      -> ${sources.join('; ')}`)
  }
}
console.log(
  `\nChanged paths: ${changed.length}. Matching a source: ${lines.length}.`,
)
if (lines.length) console.log(lines.join('\n'))
const order = [...affected].sort()
console.log(`\nAffected: ${order.length ? order.join(', ') : 'none'}`)
if (affected.has('PDF')) console.log('A "PDF" source changed: build the PDF.')

// Step 3: whether a capture can change any screenshot. A change to a stack
// image source, a capture script, a sample input, the manifest or a Compose
// file calls for a full capture; a change to workflow scripts alone, for those
// workflows only. A path that none of these match cannot change an image.
const reasons = changed
  .map((file) => ({ file, reason: captureReason(file) }))
  .filter(({ reason }) => reason)
if (reasons.length === 0) {
  console.log('\nCapture: not needed. No changed path can change a screenshot.')
} else {
  const workflows = [
    ...new Set(reasons.map(({ reason }) => reason.workflow).filter(Boolean)),
  ].sort()
  const everyWorkflow = reasons.some(({ reason }) => !reason.workflow)
  const options = workflows.map((workflow) => `--workflow ${workflow}`)
  console.log(
    everyWorkflow
      ? '\nCapture: needed, every workflow (npm run docs:screenshots).'
      : '\nCapture: needed, these workflows only ' +
          `(node scripts/user-manual/screenshots.mjs ${options.join(' ')}).`,
  )
  for (const { file, reason } of reasons) {
    const why = reason.workflow
      ? `workflow ${reason.workflow}`
      : reason.services
        ? `source of ${reason.services.join(', ')}: rebuild before capturing`
        : 'capture input'
    console.log(`  ${file} (${why})`)
  }
}

// Step 5: open items whose evidence names a changed file.
if (existsSync(OPEN_ITEMS)) {
  const paths = new Set(changed)
  const basenames = new Set(changed.map((file) => path.posix.basename(file)))
  // A cited path, or a bare name of a file at the repository root (such as
  // README.md), must match exactly. Any other bare name matches by file name.
  const isChanged = (name) =>
    name.includes('/') || existsSync(name)
      ? paths.has(name)
      : basenames.has(name)
  const items = []
  for (const row of readFileSync(OPEN_ITEMS, 'utf8').split('\n')) {
    const cells = row.split('|').map((cell) => cell.trim())
    // Columns: ID, Kind, Chapter, Item, Evidence, Status.
    if (!/^OI-\d{3}$/.test(cells[1] ?? '') || !cells[6]?.startsWith('Open'))
      continue
    const cited = [...cells[5].matchAll(/`([^`]+)`/g)].map((match) => match[1])
    const hit = cited.filter(isChanged)
    if (hit.length) items.push(`  ${cells[1]}: ${hit.join(', ')}`)
  }
  console.log(`\nOpen items citing a changed file: ${items.length}`)
  if (items.length) console.log(items.join('\n'))
}
