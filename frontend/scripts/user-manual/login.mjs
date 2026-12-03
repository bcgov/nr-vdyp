// Signs in to the local VDYP stack with Business BCeID and saves the browser
// session for the user manual capture scripts (VDYP-1511).
//
//   cd frontend
//   npm run docs:login              reuse the saved session when still valid
//   npm run docs:login -- --fresh   always sign in again
//
// When a sign-in is needed, it asks for the Business BCeID user name and
// password in the terminal (the password is not shown), unless
// USER_MANUAL_BCEID_USERNAME and USER_MANUAL_BCEID_PASSWORD are set. Set
// USER_MANUAL_HEADED=1 to watch the browser.
import { chromium } from 'playwright-core'

import { newSignedInContext } from './auth.mjs'
import { AUTH_STATE_PATH, isHeaded } from './config.mjs'

const fresh = process.argv.includes('--fresh')

const browser = await chromium.launch({ headless: !isHeaded() })
try {
  const { context, reusedSession } = await newSignedInContext(browser, {
    fresh,
    prompt: true,
  })
  await context.close()
  console.log(
    reusedSession
      ? 'The saved session is still valid. No sign-in was needed.'
      : `Signed in. Session saved to ${AUTH_STATE_PATH}.`,
  )
} catch (error) {
  console.error(`Sign-in failed: ${error.message}`)
  process.exitCode = 1
} finally {
  await browser.close()
}
