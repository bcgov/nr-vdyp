// Checks everything the capture and the seeding need, in one run, and prints
// how to fix each problem.
//
//   cd frontend
//   npm run docs:doctor
//
// It checks that:
// - the vdyp-ui, vdyp-backend and vdyp-batch containers run, each on the
//   latest image built for it;
// - no image is older than a change to the sources it is built from (a file
//   written after the build, by an edit, a commit or a branch switch, or a
//   file deleted since);
// - the saved sign-in session is valid;
// - the UI container serves the settings the screenshots need;
// - the sample projections are ready, and no other projection would appear.
//
// It changes nothing: it rebuilds nothing, signs in only with the credentials
// the environment supplies (as the capture does), and never prompts. Exits
// with code 1 when any check fails.
import { execFileSync } from 'node:child_process'
import { existsSync, statSync } from 'node:fs'
import path from 'node:path'

import { chromium } from 'playwright-core'

import { newSignedInContext } from './auth.mjs'
import { REPO_ROOT, isHeaded } from './config.mjs'
import { sampleProblems, uiSettingsProblem } from './preconditions.mjs'
import {
  COMPOSE_FILES,
  STACK_SERVICES,
  composeCommand,
  isImageSource,
} from './stack.mjs'

/** Changed files listed for one stale image, at most. */
const LISTED_FILES = 5

const results = []

const report = (status, check, detail, fix) =>
  results.push({ status, check, detail, fix })
const ok = (check, detail) => report('ok', check, detail)
const problem = (check, detail, fix) => report('PROBLEM', check, detail, fix)
const skipped = (check, detail) => report('skipped', check, detail)

const run = (command, args) =>
  execFileSync(command, args, {
    cwd: REPO_ROOT,
    encoding: 'utf8',
    stdio: ['ignore', 'pipe', 'pipe'],
  }).trim()

const lines = (text) => text.split('\n').filter(Boolean)

// ---------------------------------------------------------------------------
// Containers and images
// ---------------------------------------------------------------------------

/** Returns the Compose state of each stack service, by service name. */
const readContainers = () => {
  const output = run('docker', [
    'compose',
    ...COMPOSE_FILES.flatMap((file) => ['-f', file]),
    'ps',
    '--all',
    '--format',
    'json',
    ...STACK_SERVICES.map((entry) => entry.service),
  ])
  // Compose prints one JSON object per line; older versions print one array.
  const parsed = output.startsWith('[')
    ? JSON.parse(output)
    : lines(output).map((line) => JSON.parse(line))
  return new Map(parsed.map((container) => [container.Service, container]))
}

const inspect = (kind, name, format) =>
  run('docker', [kind, 'inspect', '--format', format, name])

/**
 * Returns the repository paths deleted since the time `since`: committed
 * changes since then, judged from what HEAD pointed to at that time so that a
 * branch switch counts (or from the commits made since then, when the reflog
 * does not reach back that far), whose file no longer exists.
 */
const deletedSince = (since) => {
  let changed
  try {
    const before = run('git', [
      'rev-parse',
      '--verify',
      '--quiet',
      `HEAD@{${since.toISOString()}}`,
    ])
    const oldest = lines(run('git', ['log', '-g', '--format=%ct'])).at(-1)
    if (Number(oldest) * 1000 > since.getTime()) {
      throw new Error('The reflog does not reach back far enough.')
    }
    changed = lines(run('git', ['diff', '--name-only', before, 'HEAD']))
  } catch {
    changed = lines(
      run('git', [
        'log',
        `--since=${since.toISOString()}`,
        '--name-only',
        '--format=',
      ]),
    )
  }
  return changed.filter((file) => !existsSync(path.join(REPO_ROOT, file)))
}

/**
 * Returns the files of the repository (tracked, or untracked and not ignored)
 * that an image built at the time `since` may not hold: files written after
 * it, and files deleted since. A file last written before the build had the
 * same content when the image was built, even if it was committed later. Git
 * rewrites the files a checkout changes, so a branch switch counts.
 */
const staleSources = (stackService, since) => {
  const files = [
    ...lines(run('git', ['ls-files'])),
    ...lines(run('git', ['ls-files', '--others', '--exclude-standard'])),
  ].filter((file) => isImageSource(stackService, file))
  const written = files.filter((file) => {
    const absolute = path.join(REPO_ROOT, file)
    return existsSync(absolute) && statSync(absolute).mtimeMs > since.getTime()
  })
  const deleted = deletedSince(since).filter((file) =>
    isImageSource(stackService, file),
  )
  return [...new Set([...written, ...deleted])].sort()
}

/**
 * Checks each stack container and its image. Returns true when every
 * container runs, so the application checks can follow.
 */
const checkStack = () => {
  let containers
  try {
    containers = readContainers()
  } catch (error) {
    problem(
      'Docker',
      `docker compose ps failed: ${error.message.split('\n')[0]}`,
      'Start Docker Desktop.',
    )
    return false
  }

  const stopped = STACK_SERVICES.map((entry) => entry.service).filter(
    (service) => containers.get(service)?.State !== 'running',
  )
  if (stopped.length > 0) {
    problem(
      'Stack',
      `not running: ${stopped.join(', ')}`,
      `${composeCommand('up -d')} (from the repository root)`,
    )
  } else {
    ok('Stack', 'vdyp-ui, vdyp-backend and vdyp-batch are running')
  }

  const rebuild = []
  for (const stackService of STACK_SERVICES) {
    const container = containers.get(stackService.service)
    if (!container) continue
    const imageId = inspect('container', container.ID, '{{.Image}}')
    const created = new Date(inspect('image', imageId, '{{.Created}}'))
    const label = `Image ${stackService.service}`

    const latestId = inspect('image', container.Image, '{{.Id}}')
    if (latestId !== imageId) {
      problem(
        label,
        'the container runs an older image than the latest build',
        `${composeCommand('up -d', stackService.service)}`,
      )
    }

    const changed = staleSources(stackService, created)
    if (changed.length === 0) {
      ok(label, `built ${created.toISOString()}, no source written since`)
      continue
    }
    const listed = changed.slice(0, LISTED_FILES).join(', ')
    const more =
      changed.length > LISTED_FILES
        ? ` and ${changed.length - LISTED_FILES} more`
        : ''
    problem(
      label,
      `built ${created.toISOString()}; ${changed.length} source file(s) written or deleted since, so it may not hold them: ${listed}${more}`,
      'rebuild (see below)',
    )
    rebuild.push(stackService)
  }

  if (rebuild.length > 0) {
    const services = rebuild.map((entry) => entry.service).join(' ')
    const reseed = rebuild.some((entry) => entry.reseed)
      ? ', then npm run docs:seed in frontend/'
      : ''
    problem(
      'Rebuild',
      `may be stale: ${services}. A file saved again with the same content also counts`,
      `${composeCommand('up -d --build --no-deps', services)}${reseed}`,
    )
  }
  return stopped.length === 0
}

// ---------------------------------------------------------------------------
// Signed-in application
// ---------------------------------------------------------------------------

const APPLICATION_CHECKS = 'UI settings, sample projections'

const checkApplication = async () => {
  const browser = await chromium.launch({ headless: !isHeaded() })
  try {
    let signedIn
    try {
      signedIn = await newSignedInContext(browser)
    } catch (error) {
      problem(
        'Session',
        error.message,
        'run npm run docs:login in frontend/, in your own terminal',
      )
      skipped(APPLICATION_CHECKS, 'they need a valid session')
      return
    }
    const { context, page } = signedIn
    try {
      ok('Session', 'the saved sign-in session is valid')

      const settings = await uiSettingsProblem(page)
      if (settings) {
        problem(
          'UI settings',
          settings,
          `${composeCommand('up -d', 'vdyp-ui')}`,
        )
      } else {
        ok('UI settings', 'served as the screenshots need')
      }

      const { notReady, others } = await sampleProblems(page)
      if (notReady.length > 0) {
        problem(
          'Samples',
          notReady.join('; '),
          'run node scripts/user-manual/seed.mjs --missing in frontend/ (or npm run docs:seed after a vdyp-backend or vdyp-batch rebuild)',
        )
      } else {
        ok('Samples', 'every sample projection is ready')
      }
      if (others) {
        problem(
          'Other projections',
          others,
          'they belong to the signed-in user, who decides whether to delete them',
        )
      }
    } finally {
      await context.close()
    }
  } finally {
    await browser.close()
  }
}

// ---------------------------------------------------------------------------
// Report
// ---------------------------------------------------------------------------

const printReport = () => {
  console.log('User manual preflight')
  const width = Math.max(...results.map((result) => result.status.length))
  for (const { status, check, detail, fix } of results) {
    console.log(`  ${status.padEnd(width)}  ${check}: ${detail}`)
    if (fix) console.log(`  ${' '.repeat(width)}  Fix: ${fix}`)
  }
  const problems = results.filter((result) => result.status === 'PROBLEM')
  console.log(
    problems.length === 0
      ? 'Ready to seed and capture.'
      : `${problems.length} problem(s) found.`,
  )
  if (problems.length > 0) process.exitCode = 1
}

try {
  if (checkStack()) {
    await checkApplication()
  } else {
    skipped(`Session, ${APPLICATION_CHECKS}`, 'they need the running stack')
  }
} catch (error) {
  problem('Preflight', `stopped: ${error.message}`)
}
printReport()
