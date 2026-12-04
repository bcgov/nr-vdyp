// The local stack the screenshots come from, the repository paths each of its
// images is built from, and the paths whose change calls for a new capture.
//
// Shared by doctor.mjs and the skill's changed-sources.mjs (VDYP-1511). It
// imports no browser code, so either can load it without Playwright.
import path from 'node:path'

import { REPO_ROOT } from './config.mjs'
import { SEED_PROJECTIONS } from './seed-data.mjs'

/** The Compose files that start the stack with the user manual settings. */
export const COMPOSE_FILES = Object.freeze([
  'docker-compose.yml',
  'docker-compose.override.yml',
  'docker-compose.user-manual.yml',
])

/** The Compose command, as a user types it from the repository root. */
export const composeCommand = (...args) =>
  [
    'docker compose',
    ...COMPOSE_FILES.map((file) => `-f ${file}`),
    ...args,
  ].join(' ')

const under =
  (...folders) =>
  (file) =>
    folders.some((folder) => file.startsWith(folder))

const oneOf =
  (...files) =>
  (file) =>
    files.includes(file)

/**
 * Paths inside a build context that do not change what the image does: tests,
 * which the image build skips or never imports, and documentation.
 */
const isBuildNoise = (file) =>
  file.includes('/src/test/') || /\.cy\.ts$|\.md$/.test(file)

/**
 * Sources of both Java images. docker-compose.user-manual.yml builds them from
 * user-manual.Dockerfile, which also reads the vdyp-test-oracle POM.
 */
const JAVA_BUILD = [
  under('lib/', 'buildtools/'),
  oneOf(
    'pom.xml',
    'vdyp-test-oracle/pom.xml',
    'user-manual.Dockerfile',
    'user-manual.Dockerfile.dockerignore',
  ),
]

/**
 * The services built from this repository, with the paths their Dockerfiles
 * copy into the build. `reseed` marks the services that run the projections,
 * so the sample projections must be run again after a rebuild.
 */
export const STACK_SERVICES = Object.freeze([
  {
    service: 'vdyp-ui',
    reseed: false,
    sources: [
      under('frontend/src/', 'frontend/public/'),
      oneOf('frontend/index.html', 'frontend/Caddyfile', 'frontend/Dockerfile'),
      // frontend/Dockerfile copies the top-level *.json and *.ts files.
      (file) => /^frontend\/[^/]+\.(json|ts)$/.test(file),
    ],
  },
  {
    service: 'vdyp-backend',
    reseed: true,
    sources: [under('backend/'), ...JAVA_BUILD],
  },
  {
    service: 'vdyp-batch',
    reseed: true,
    sources: [under('batch/'), ...JAVA_BUILD],
  },
])

/** Returns true when a change to the repository path can change the image. */
export const isImageSource = (stackService, file) =>
  !isBuildNoise(file) && stackService.sources.some((matches) => matches(file))

const toRepoPath = (file) =>
  path.relative(REPO_ROOT, file).split(path.sep).join('/')

/** The folders that hold the sample input files the seeding uploads. */
const SAMPLE_INPUT_FOLDERS = [
  ...new Set(
    SEED_PROJECTIONS.filter((seed) => seed.files).map(
      (seed) => `${toRepoPath(path.dirname(seed.files.polygonFile))}/`,
    ),
  ),
]

const SCRIPT_FOLDER = 'frontend/scripts/user-manual/'
const WORKFLOW_FOLDER = `${SCRIPT_FOLDER}workflows/`

/**
 * Scripts that only sign in or check, and so never change an image. A change
 * to any other script in SCRIPT_FOLDER calls for a capture.
 */
const SCRIPTS_WITHOUT_IMAGES = new Set([
  'auth.mjs',
  'credentials.mjs',
  'coverage.mjs',
  'doctor.mjs',
  'login.mjs',
  'manifest.mjs',
  'preconditions.mjs',
  'stack.mjs',
])

const isCaptureScript = (file) =>
  file.startsWith(SCRIPT_FOLDER) &&
  !SCRIPTS_WITHOUT_IMAGES.has(file.slice(SCRIPT_FOLDER.length))

const CAPTURE_INPUTS = [
  isCaptureScript,
  under(...SAMPLE_INPUT_FOLDERS),
  oneOf('docs/user-manual/screenshots.json', ...COMPOSE_FILES),
]

/**
 * Returns why a change to the repository path calls for a new capture, or
 * null when it cannot change a screenshot:
 * - { workflow } for a workflow script, which only that workflow captures;
 * - { services } for a source of stack images, naming each image;
 * - { capture: true } for any other capture input (scripts, sample inputs,
 *   the manifest, the Compose files).
 */
export const captureReason = (file) => {
  if (file.startsWith(WORKFLOW_FOLDER) && file.endsWith('.mjs')) {
    return { workflow: file.slice(WORKFLOW_FOLDER.length, -'.mjs'.length) }
  }
  if (CAPTURE_INPUTS.some((matches) => matches(file))) return { capture: true }
  const services = STACK_SERVICES.filter((candidate) =>
    isImageSource(candidate, file),
  ).map((candidate) => candidate.service)
  return services.length > 0 ? { services } : null
}
