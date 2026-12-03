// Sample projections for the user manual screenshots.
//
// seed.mjs creates these projections through the user interface, and deletes
// earlier copies by exact title first, so every run leaves the same set.
// freeze.mjs shows each projection with its fixed `shownAt` time.
import path from 'node:path'

import { SAMPLE_INPUT_ROOT } from './config.mjs'

export const METHOD = Object.freeze({
  FILE_UPLOAD: 'File Upload',
  MANUAL_INPUT: 'Manual Input',
})

/**
 * Sample titles, kept short so they fit the list's title column. Workflows
 * refer to the samples through these names.
 */
export const SAMPLE = Object.freeze({
  STAND: 'Pine Spruce Stand',
  POLYGONS: 'Inventory Polygons',
  ALERTS: 'Polygon Alerts',
  DRAFT_STAND: 'Draft Stand',
  DRAFT_UPLOAD: 'Draft Upload',
})

/** How far seeding takes a projection. */
export const SEED_STATE = Object.freeze({
  DRAFT: 'Draft',
  RUN: 'Run',
})

/** The polygon and layer files of an integration test case. */
export const sampleInput = (caseName) => ({
  polygonFile: path.join(
    SAMPLE_INPUT_ROOT,
    caseName,
    'input',
    'VDYP7_INPUT_POLY.csv',
  ),
  layerFile: path.join(
    SAMPLE_INPUT_ROOT,
    caseName,
    'input',
    'VDYP7_INPUT_LAYER.csv',
  ),
})

export const MANUAL_STAND = Object.freeze({
  species: [
    { name: 'Lodgepole Pine', percent: '70' },
    { name: 'White Spruce', percent: '30' },
  ],
  becZone: 'SBS',
})

/**
 * The seed set. Titles must be unique: cleanup deletes the signed-in user's
 * projections whose title matches one of these exactly.
 */
export const SEED_PROJECTIONS = Object.freeze([
  {
    title: SAMPLE.STAND,
    description: 'Lodgepole pine and white spruce.',
    method: METHOD.MANUAL_INPUT,
    state: SEED_STATE.RUN,
    expectedStatus: 'READY',
    stand: MANUAL_STAND,
    ages: { starting: '10', finishing: '300', increment: '10' },
    shownAt: '2026-11-20T09:20:00-07:00',
  },
  {
    title: SAMPLE.POLYGONS,
    description: 'Nine polygons from input files.',
    method: METHOD.FILE_UPLOAD,
    state: SEED_STATE.RUN,
    expectedStatus: 'READY',
    files: sampleInput('basic-noback'),
    ages: { starting: '10', finishing: '100', increment: '10' },
    shownAt: '2026-11-20T09:45:00-07:00',
  },
  {
    title: SAMPLE.ALERTS,
    description: 'A layer whose species total 140%.',
    method: METHOD.FILE_UPLOAD,
    state: SEED_STATE.RUN,
    expectedStatus: 'READY',
    files: sampleInput('vdyp-1376'),
    ages: { starting: '10', finishing: '100', increment: '10' },
    shownAt: '2026-11-20T10:05:00-07:00',
  },
  {
    title: SAMPLE.DRAFT_STAND,
    description: 'Species entered, not yet run.',
    method: METHOD.MANUAL_INPUT,
    state: SEED_STATE.DRAFT,
    expectedStatus: 'DRAFT',
    stand: MANUAL_STAND,
    shownAt: '2026-11-20T10:25:00-07:00',
  },
  {
    title: SAMPLE.DRAFT_UPLOAD,
    description: 'Waiting for input files.',
    method: METHOD.FILE_UPLOAD,
    state: SEED_STATE.DRAFT,
    expectedStatus: 'DRAFT',
    ages: { starting: '10', finishing: '100', increment: '10' },
    shownAt: '2026-11-20T10:40:00-07:00',
  },
])

export const SEED_TITLES = Object.freeze(
  new Set(SEED_PROJECTIONS.map((seed) => seed.title)),
)
