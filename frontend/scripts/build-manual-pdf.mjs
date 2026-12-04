// Builds the user manual PDF from the chapters in docs/user-manual/.
//
//   cd frontend
//   npm run docs:pdf
//   node scripts/build-manual-pdf.mjs --manual <dir> --output <file>
//                                     build another chapter folder (testing)
//
// Reads docs/user-manual/NN-*.md in file name order, checks that order against
// the chapter list in docs/user-manual/README.md, renders each chapter with
// marked, and prints one HTML document (title page, contents, chapters) to
// docs/user-manual/vdyp-user-manual.pdf with the Chromium build that
// `npx playwright-core install chromium` installs. The design is recorded in
// docs/adr/0001-build-the-user-manual-pdf-with-marked-and-playwright-core.md.
import { execFileSync } from 'node:child_process'
import {
  existsSync,
  mkdtempSync,
  readFileSync,
  readdirSync,
  rmSync,
  writeFileSync,
} from 'node:fs'
import { tmpdir, userInfo } from 'node:os'
import path from 'node:path'
import { pathToFileURL } from 'node:url'
import { parseArgs } from 'node:util'

import { Marked, TextRenderer } from 'marked'
import { chromium } from 'playwright-core'

import {
  DEVICE_SCALE_FACTOR,
  MANUAL_DIR,
  REPO_ROOT,
  TIMEZONE,
} from './user-manual/config.mjs'

const FRONTEND_DIR = path.resolve(import.meta.dirname, '..')
const PDF_NAME = 'vdyp-user-manual.pdf'

const APPLICATION = Object.freeze({
  NAME: 'Variable Density Yield Projection',
  SHORT_NAME: 'VDYP',
})

/** Chapter files: two digits, a hyphen, then lower-case words. */
const CHAPTER_FILE = /^\d\d-[a-z0-9-]+\.md$/

/** Links to chapter files in the README's "Contents" section, in order. */
const README_CHAPTER_LINK =
  /\]\(\s*(?:\.\/)?(\d\d-[a-z0-9-]+\.md)(?:#[^)\s]*)?\s*\)/g

/** A link with a scheme, such as https: or mailto:, leaves the manual. */
const EXTERNAL_LINK = /^[a-z][a-z0-9+.-]*:/i

const { values: options } = parseArgs({
  options: {
    manual: { type: 'string', default: MANUAL_DIR },
    output: { type: 'string' },
  },
})

const manualDir = path.resolve(options.manual)
const outputPath = path.resolve(
  options.output ?? path.join(manualDir, PDF_NAME),
)

// ---------------------------------------------------------------------------
// Chapters
// ---------------------------------------------------------------------------

const BYTE_ORDER_MARK = String.fromCodePoint(0xfeff)

/** Reads a Markdown file, without the byte order mark some Windows editors add. */
const readMarkdown = (file) => {
  const text = readFileSync(path.join(manualDir, file), 'utf8')
  return text.startsWith(BYTE_ORDER_MARK) ? text.slice(1) : text
}

const listChapters = () =>
  readdirSync(manualDir)
    .filter((file) => CHAPTER_FILE.test(file))
    .sort()

/** Returns the chapter files the README lists under "## Contents", in order. */
const readmeChapters = () => {
  if (!existsSync(path.join(manualDir, 'README.md'))) {
    throw new Error(
      `README.md is missing from ${manualDir}; it lists the chapters.`,
    )
  }
  const readme = readMarkdown('README.md')
  const contents = readme.split(/^## Contents\s*$/m)[1]?.split(/^## /m)[0]
  if (contents === undefined) {
    throw new Error('README.md has no "## Contents" section.')
  }
  const files = [...contents.matchAll(README_CHAPTER_LINK)].map(
    (match) => match[1],
  )
  return [...new Set(files)]
}

const checkChapterOrder = (chapters) => {
  const listed = readmeChapters()
  if (chapters.length === 0) {
    throw new Error(`No chapter files (NN-name.md) in ${manualDir}.`)
  }
  if (listed.join('\n') !== chapters.join('\n')) {
    throw new Error(
      'The chapter files and the README "Contents" list differ.\n' +
        `  Files:  ${chapters.join(', ')}\n` +
        `  README: ${listed.join(', ')}`,
    )
  }
}

// ---------------------------------------------------------------------------
// Markdown to HTML
// ---------------------------------------------------------------------------

const escapeHtml = (text) =>
  text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')

const ENTITIES = { amp: '&', lt: '<', gt: '>', quot: '"', '#39': "'" }

/**
 * Renders inline Markdown tokens as plain text: the text of emphasis, code,
 * links and images, without inline HTML tags, with the character references
 * in ENTITIES decoded. It works on the tokens rather than on the rendered
 * HTML, so no HTML is ever stripped or decoded. Use the result as text only,
 * and escape it (escapeHtml) to put it in HTML.
 */
class PlainTextRenderer extends TextRenderer {
  html() {
    return ''
  }

  text({ text }) {
    return text.replace(/&(amp|lt|gt|quot|#39);/g, (_, name) => ENTITIES[name])
  }
}

const plainTextRenderer = new PlainTextRenderer()

/**
 * Heading anchor as GitHub makes it, so links that work in the repository
 * also work in the PDF: lower case, punctuation removed, each space a hyphen.
 */
const githubSlug = (text) =>
  text
    .toLowerCase()
    .replace(/[^\p{L}\p{M}\p{N}\p{Pc} -]/gu, '')
    .replace(/ /g, '-')

const chapterId = (file) => path.basename(file, '.md')

/**
 * Renders one chapter. Heading IDs are prefixed with the chapter ID, so they
 * are unique in the book; the first-level heading's ID is the chapter ID.
 * Links between chapters become links inside the PDF, links to files outside
 * the manual become plain text, and images become figures captioned with their
 * alternative text. Adds every ID to `ids`, every internal link to `links` and
 * every problem found to `problems`. Returns { html, titles }, where titles
 * holds the plain text of each first-level heading. (An error thrown inside a
 * marked renderer would reach the user with a request to report it to marked.)
 */
const renderChapter = (file, chapters, { ids, links, problems }) => {
  const titles = []
  const id = chapterId(file)
  const slugCount = new Map()
  const uniqueSlug = (text) => {
    const base = githubSlug(text)
    const count = slugCount.get(base) ?? 0
    slugCount.set(base, count + 1)
    return count === 0 ? base : `${base}-${count}`
  }
  const internalLink = (target, inner, href) => {
    links.push({ file, target, href })
    return `<a href="#${target}">${inner}</a>`
  }

  const marked = new Marked({
    gfm: true,
    renderer: {
      heading({ tokens, depth }) {
        const inner = this.parser.parseInline(tokens)
        const text = this.parser.parseInline(tokens, plainTextRenderer)
        const slugId = `${id}--${uniqueSlug(text)}`
        ids.add(slugId)
        if (depth === 1) {
          titles.push(text.trim())
          // The chapter ID for the contents, and the GitHub anchor for links.
          ids.add(id)
          return `<h1 id="${id}"><span id="${slugId}"></span>${inner}</h1>\n`
        }
        return `<h${depth} id="${slugId}">${inner}</h${depth}>\n`
      },
      link({ href, title, tokens }) {
        const inner = this.parser.parseInline(tokens)
        if (EXTERNAL_LINK.test(href)) {
          const titleAttribute = title ? ` title="${escapeHtml(title)}"` : ''
          return `<a href="${escapeHtml(href)}"${titleAttribute}>${inner}</a>`
        }
        const [target, anchor] = href.split('#')
        if (target === '') return internalLink(`${id}--${anchor}`, inner, href)
        const targetFile = path.posix.normalize(target.replace(/^\.\//, ''))
        if (!chapters.includes(targetFile)) return inner
        const targetId = chapterId(targetFile)
        return internalLink(
          anchor ? `${targetId}--${anchor}` : targetId,
          inner,
          href,
        )
      },
      image({ href, text }) {
        if (EXTERNAL_LINK.test(href) || path.isAbsolute(href)) {
          problems.push(
            `${file}: image ${href} is not a file in the manual folder`,
          )
          return ''
        }
        const imagePath = path.resolve(manualDir, href)
        if (!existsSync(imagePath)) {
          problems.push(`${file}: image ${href} does not exist`)
          return ''
        }
        const alt = escapeHtml(text)
        const caption = text ? `<figcaption>${alt}</figcaption>` : ''
        return `<figure><img src="${pathToFileURL(imagePath).href}" alt="${alt}">${caption}</figure>`
      },
      paragraph({ tokens }) {
        const inner = this.parser.parseInline(tokens)
        // A paragraph that holds only images holds figures, which HTML does
        // not allow inside <p>.
        const onlyImages = tokens.every(
          (token) =>
            token.type === 'image' ||
            (token.type === 'text' && token.raw.trim() === ''),
        )
        return onlyImages ? `${inner}\n` : `<p>${inner}</p>\n`
      },
    },
  })
  return { html: marked.parse(readMarkdown(file)), titles }
}

/** Title of a chapter: the text of its only first-level heading. */
const chapterTitle = (file, titles, problems) => {
  if (titles.length !== 1) {
    problems.push(
      `${file}: needs exactly one first-level heading (# Title), found ${titles.length}`,
    )
    return chapterId(file)
  }
  return titles[0]
}

/** Renders every chapter, or fails with every problem found in them. */
const renderChapters = (chapters) => {
  const ids = new Set()
  const links = []
  const problems = []
  const rendered = chapters.map((file) => {
    const { html, titles } = renderChapter(file, chapters, {
      ids,
      links,
      problems,
    })
    const title = chapterTitle(file, titles, problems)
    return { file, id: chapterId(file), title, html }
  })
  for (const link of links) {
    if (!ids.has(link.target)) {
      problems.push(
        `${link.file}: link to a heading that does not exist: ${link.href}`,
      )
    }
  }
  if (problems.length > 0) {
    throw new Error(`The chapters have problems:\n  ${problems.join('\n  ')}`)
  }
  return rendered
}

// ---------------------------------------------------------------------------
// Document
// ---------------------------------------------------------------------------

const applicationVersion = () =>
  JSON.parse(readFileSync(path.join(FRONTEND_DIR, 'package.json'), 'utf8'))
    .version

const shortCommit = () => {
  try {
    return execFileSync('git', ['rev-parse', '--short', 'HEAD'], {
      cwd: REPO_ROOT,
      encoding: 'utf8',
    }).trim()
  } catch {
    return ''
  }
}

const generationDate = () =>
  new Intl.DateTimeFormat('en-CA', {
    dateStyle: 'long',
    timeZone: TIMEZONE,
  }).format(new Date())

const packageFile = (...parts) =>
  pathToFileURL(path.join(FRONTEND_DIR, 'node_modules', ...parts)).href

/** A CSS string literal. */
const cssString = (text) => `"${text.replace(/["\\]/g, '\\$&')}"`

/**
 * Print stylesheet. Colours come from the BC Gov design tokens and the font is
 * BC Sans, both linked from the packages the frontend already uses. The page
 * footer is drawn in the page margin boxes, so the title page can omit it.
 */
const style = (version) => `
@page {
  size: Letter;
  margin: 20mm 18mm 18mm;
  @bottom-left {
    content: ${cssString(`${APPLICATION.SHORT_NAME} User Manual, version ${version}`)};
    font-family: BCSans, Verdana, Arial, sans-serif; font-size: 7.5pt; color: #474543;
  }
  @bottom-right {
    content: "Page " counter(page) " of " counter(pages);
    font-family: BCSans, Verdana, Arial, sans-serif; font-size: 7.5pt; color: #474543;
  }
}
@page :first {
  margin: 0;
  @bottom-left { content: none; }
  @bottom-right { content: none; }
}
:root {
  --ink: var(--typography-color-primary);
  --muted: var(--typography-color-secondary);
  --blue: var(--theme-primary-blue);
  --blue-light: var(--theme-blue-90);
  --gold: var(--theme-primary-gold);
  --rule: var(--surface-color-border-default);
  --tint: var(--theme-gray-20);
  --note: var(--theme-blue-10);
}
* { box-sizing: border-box; }
html { font-family: BCSans, 'Noto Sans', Verdana, Arial, sans-serif; font-size: 10.5pt; line-height: 1.5; color: var(--ink); }
body { margin: 0; }
a { color: var(--typography-color-link); text-decoration: none; }

.title-page { position: relative; width: 215.9mm; height: 279.4mm; overflow: hidden; background: var(--blue); color: #fff; break-after: page; }
.title-page::before { content: ''; position: absolute; top: 0; left: 0; right: 0; height: 9mm; background: var(--gold); }
.title-page .inner { position: absolute; top: 70mm; left: 22mm; right: 22mm; }
.title-page .kicker { color: var(--gold); font-size: 11pt; font-weight: 700; letter-spacing: 0.18em; text-transform: uppercase; }
.title-page h1 { margin: 6mm 0 4mm; padding: 0; border: 0; color: #fff; font-size: 34pt; line-height: 1.15; }
.title-page .subtitle { font-size: 18pt; font-weight: 300; }
.title-page .bar { width: 28mm; height: 2mm; margin: 12mm 0; background: var(--gold); }
.title-page .details { font-size: 10.5pt; line-height: 1.8; }
.title-page .audience { position: absolute; left: 22mm; bottom: 20mm; font-size: 10pt; }

.contents { break-after: page; }
.contents h1 { border: 0; }
.contents ol { list-style: none; margin: 8mm 0 0; padding: 0; }
.contents li { border-bottom: 1px solid var(--rule); }
.contents a { display: flex; gap: 6mm; padding: 3mm 0; color: var(--ink); font-size: 12pt; }
.contents .number { width: 9mm; color: var(--blue-light); font-weight: 700; text-align: right; }

.chapter { break-before: page; }
h1 { margin: 0 0 6mm; padding-bottom: 3mm; border-bottom: 2.5px solid var(--gold); color: var(--blue); font-size: 22pt; line-height: 1.2; }
h2 { margin: 8mm 0 3mm; color: var(--blue); font-size: 15pt; line-height: 1.25; }
h3 { margin: 6mm 0 2mm; color: var(--blue-light); font-size: 12pt; }
h4 { margin: 5mm 0 2mm; font-size: 10.5pt; }
h1, h2, h3, h4 { break-after: avoid; break-inside: avoid; }
.keep-with-next { break-inside: avoid; }
/* Room for a table's header and first rows below a heading, so the heading is not left at the foot of a page. */
.before-table::after { content: ''; display: block; height: 25mm; margin-bottom: -25mm; }
p, ul, ol { margin: 0 0 3mm; }
li { margin-bottom: 1mm; }
li > ul, li > ol { margin: 1mm 0 0; }
p, li { orphans: 2; widows: 2; }
code { padding: 0.3mm 1.2mm; border-radius: 1mm; background: var(--tint); font-family: Consolas, 'Courier New', monospace; font-size: 9pt; }
pre { margin: 0 0 4mm; padding: 3mm 4mm; border-radius: 1.5mm; background: var(--tint); white-space: pre-wrap; break-inside: avoid; }
pre code { padding: 0; background: none; }
blockquote { margin: 0 0 4mm; padding: 3mm 4mm; border-left: 1.2mm solid var(--blue-light); background: var(--note); break-inside: avoid; }
blockquote > :last-child { margin-bottom: 0; }

table { width: 100%; margin: 3mm 0 5mm; border-collapse: collapse; font-size: 9.3pt; }
thead { display: table-header-group; }
tr { break-inside: avoid; }
th { padding: 2mm 2.5mm; background: var(--blue); color: #fff; font-weight: 700; text-align: left; vertical-align: bottom; }
td { padding: 2mm 2.5mm; border-bottom: 1px solid var(--rule); vertical-align: top; }
tbody tr:nth-child(even) td { background: var(--tint); }

figure { margin: 4mm 0 6mm; text-align: center; break-inside: avoid; }
figure img { max-width: 100%; max-height: 150mm; border: 1px solid var(--rule); border-radius: 1mm; }
figcaption { margin-top: 2mm; color: var(--muted); font-size: 8.8pt; font-style: italic; }
`

const buildDocument = (chapters, { version, commit, date }) => {
  const contents = chapters
    .map(
      (chapter, index) =>
        `<li><a href="#${chapter.id}"><span class="number">${index + 1}</span><span>${escapeHtml(chapter.title)}</span></a></li>`,
    )
    .join('\n')
  const body = chapters
    .map((chapter) => `<section class="chapter">${chapter.html}</section>`)
    .join('\n')
  const details = [
    `Version ${escapeHtml(version)}`,
    `Generated ${escapeHtml(date)}`,
    commit ? `Commit ${escapeHtml(commit)}` : '',
  ]
    .filter(Boolean)
    .join('<br>')

  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>${APPLICATION.SHORT_NAME} User Manual</title>
<link rel="stylesheet" href="${packageFile('@bcgov', 'design-tokens', 'css', 'variables.css')}">
<link rel="stylesheet" href="${packageFile('@bcgov', 'bc-sans', 'css', 'BCSans.css')}">
<style>${style(version)}</style>
</head>
<body>
<section class="title-page">
  <div class="inner">
    <div class="kicker">${APPLICATION.SHORT_NAME}</div>
    <h1>${APPLICATION.NAME}</h1>
    <div class="subtitle">User Manual</div>
    <div class="bar"></div>
    <div class="details">${details}</div>
  </div>
  <div class="audience">For users of the ${APPLICATION.SHORT_NAME} web application</div>
</section>
<section class="contents"><h1>Contents</h1><ol>${contents}</ol></section>
${body}
</body>
</html>`
}

// ---------------------------------------------------------------------------
// Printing and checks
// ---------------------------------------------------------------------------

/**
 * Keeps each heading on the same page as what follows it. Chromium does not
 * honour `break-after: avoid` before a figure, so a heading and the next block
 * are wrapped in an element that must not break. Headings are taken last to
 * first, so a heading directly above another heading joins that group. A
 * table may break between rows, so a heading above a table only reserves room
 * for its first rows (see .before-table).
 */
const keepHeadingsWithNext = (page) =>
  page.evaluate(() => {
    const headings = [...document.querySelectorAll('.chapter :is(h2, h3, h4)')]
    for (const heading of headings.reverse()) {
      const next = heading.nextElementSibling
      if (!next) continue
      if (next.matches('table')) {
        heading.classList.add('before-table')
        continue
      }
      const group = document.createElement('div')
      group.className = 'keep-with-next'
      heading.before(group)
      group.append(heading, next)
    }
  })

/**
 * Shows each screenshot no wider than it appeared on screen. The images hold
 * DEVICE_SCALE_FACTOR image pixels per CSS pixel, so a small capture such as a
 * dialog would otherwise print larger than the application shows it. Only the
 * maximum width is set, so the stylesheet limits still keep the proportions.
 */
const sizeImagesAtCssSize = (page) =>
  page.evaluate((factor) => {
    for (const image of document.images) {
      const cssWidth = image.naturalWidth / factor
      image.style.maxWidth = `min(100%, ${cssWidth}px)`
    }
  }, DEVICE_SCALE_FACTOR)

/**
 * Fails when the page did not load an image or the BC Sans font, or when the
 * text shows a local path or the name of the account that runs the build.
 */
const checkPage = async (page, htmlDir) => {
  const problems = await page.evaluate(async () => {
    await document.fonts.ready
    const found = []
    for (const image of document.images) {
      if (!image.complete || image.naturalWidth === 0) {
        found.push(`image not loaded: ${decodeURI(image.src)}`)
      }
    }
    if (!document.fonts.check('12px BCSans')) found.push('BC Sans not loaded')
    return found
  })
  const text = await page.evaluate(() => document.body.innerText)
  const account = userInfo().username
  const local = [
    ...[REPO_ROOT, htmlDir].flatMap((dir) => [dir, dir.replace(/\\/g, '/')]),
    ...(account.length > 2 ? [account] : []),
  ]
  for (const value of local) {
    if (text.toLowerCase().includes(value.toLowerCase())) {
      problems.push(`the manual text contains "${value}"`)
    }
  }
  if (problems.length > 0) {
    throw new Error(`The PDF was not written:\n  ${problems.join('\n  ')}`)
  }
}

/**
 * Removes the PDF and fails when it holds a file: link, which would show a
 * local path.
 */
const checkPdf = () => {
  if (readFileSync(outputPath).toString('latin1').includes('file:')) {
    rmSync(outputPath)
    throw new Error('The PDF contained a local file link and was removed.')
  }
}

const printPdf = async (html) => {
  const htmlDir = mkdtempSync(path.join(tmpdir(), 'vdyp-manual-'))
  const htmlPath = path.join(htmlDir, 'manual.html')
  writeFileSync(htmlPath, html)
  const browser = await chromium.launch()
  try {
    const page = await browser.newPage()
    await page.goto(pathToFileURL(htmlPath).href, { waitUntil: 'load' })
    await checkPage(page, htmlDir)
    await sizeImagesAtCssSize(page)
    await keepHeadingsWithNext(page)
    // The stylesheet sets the page size and draws the footer.
    await page.pdf({
      path: outputPath,
      format: 'Letter',
      printBackground: true,
      preferCSSPageSize: true,
    })
  } finally {
    await browser.close()
    rmSync(htmlDir, { recursive: true, force: true })
  }
}

try {
  const files = listChapters()
  checkChapterOrder(files)
  const chapters = renderChapters(files)
  const html = buildDocument(chapters, {
    version: applicationVersion(),
    commit: shortCommit(),
    date: generationDate(),
  })
  await printPdf(html)
  checkPdf()
  console.log(
    `Wrote ${path.relative(process.cwd(), outputPath)} (${files.length} chapters).`,
  )
} catch (error) {
  console.error(`PDF build failed: ${error.message}`)
  process.exitCode = 1
}
