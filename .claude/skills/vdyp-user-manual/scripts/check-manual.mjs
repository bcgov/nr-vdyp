// Checks the user manual chapters: one level 1 heading, no heading deeper
// than level 3, links between chapters and their headings, image alternative
// text and chapter against the manifest, and searches for terms the style
// rules exclude. It reports what it finds; judge each hit against SKILL.md.
// Usage (from the repository root): node .claude/skills/vdyp-user-manual/scripts/check-manual.mjs docs/user-manual
import { readFileSync, readdirSync } from 'node:fs'
import path from 'node:path'

const dir = process.argv[2]
const chapters = readdirSync(dir)
  .filter((f) => /^\d\d-[a-z0-9-]+\.md$/.test(f))
  .sort()
const manifest = JSON.parse(
  readFileSync(path.join(dir, 'screenshots.json'), 'utf8'),
)
const descriptions = new Map(
  manifest.screenshots.map((e) => [`${e.name}.png`, e]),
)

const slug = (text) =>
  text
    .toLowerCase()
    .replace(/[`*_]/g, '')
    .replace(/[^\p{L}\p{N}\s-]/gu, '')
    .trim()
    .replace(/\s/g, '-')

const stripCode = (text) => text.replace(/```[\s\S]*?```/g, '')
const anchors = new Map()
const texts = new Map()
for (const file of chapters) {
  const text = readFileSync(path.join(dir, file), 'utf8')
  texts.set(file, text)
  const seen = new Map()
  const set = new Set()
  for (const m of stripCode(text).matchAll(/^(#{1,6})\s+(.+)$/gm)) {
    let s = slug(m[2])
    const n = seen.get(s) ?? 0
    seen.set(s, n + 1)
    if (n > 0) s = `${s}-${n}`
    set.add(s)
  }
  anchors.set(file, set)
}

const problems = []
const warn = (file, msg) => problems.push(`${file}: ${msg}`)
for (const [file, raw] of texts) {
  const text = stripCode(raw)
  const h1 = [...text.matchAll(/^#\s+(.+)$/gm)]
  if (h1.length !== 1) warn(file, `${h1.length} level 1 headings`)
  if ([...text.matchAll(/^#{4,}\s/gm)].length)
    warn(file, 'heading deeper than level 3')
  for (const m of text.matchAll(/(?<!!)\[[^\]]*\]\(([^)\s]+)\)/g)) {
    const target = m[1]
    if (/^[a-z]+:/i.test(target)) {
      warn(file, `external link ${target}`)
      continue
    }
    const [f, a] = target.split('#')
    const linked = f === '' ? file : f
    if (!anchors.has(linked)) {
      warn(file, `link to missing file ${target}`)
      continue
    }
    if (a && !anchors.get(linked).has(a))
      warn(file, `link to missing heading ${target}`)
  }
  for (const m of text.matchAll(/!\[([^\]]*)\]\(images\/([^)\s]+)\)/g)) {
    const entry = descriptions.get(m[2])
    if (!entry) warn(file, `image ${m[2]} not in manifest`)
    else {
      if (entry.description !== m[1])
        warn(file, `alt text of ${m[2]} differs from manifest`)
      if (entry.chapter !== file)
        warn(file, `image ${m[2]} belongs to ${entry.chapter}`)
    }
  }
  if (/open-item: TEMP-/.test(text)) warn(file, 'temporary open item marker')
  const prose = text.replace(/`[^`]*`/g, '').replace(/<!--[\s\S]*?-->/g, '')
  const searches = [
    [/VDYP ?7/g, 'VDYP7 outside code formatting'],
    [/\badmin\w*|dashboard/gi, 'admin or dashboard'],
    [
      /\b(chunk|partition|thread|NATS|replica|queue size)\w*/gi,
      'batch internal',
    ],
    [/\b(e\.g\.|i\.e\.|etc\.|via)\b/g, 'Latin abbreviation'],
    [/—/g, 'em dash'],
    [
      /\b\w+n't\b|\b\w+'(re|ll|ve|d)\b|\b(it|that|there|what)'s\b/gi,
      'contraction',
    ],
    [/\b(TBD|TODO|unknown)\b/g, 'placeholder text'],
    [
      /\b(BCeID|IDIR|BC Services Card|Keycloak)\b/g,
      'identity provider or Keycloak',
    ],
  ]
  for (const [pattern, label] of searches) {
    const hits = [...prose.matchAll(pattern)].map((m) => m[0])
    if (hits.length) warn(file, `${label}: ${[...new Set(hits)].join(', ')}`)
  }
}
for (const entry of manifest.screenshots) {
  const text = texts.get(entry.chapter)
  if (text && !text.includes(`(images/${entry.name}.png)`)) {
    warn(entry.chapter, `does not show its screenshot ${entry.name}`)
  }
}
console.log(problems.length ? problems.join('\n') : 'No problems found.')
