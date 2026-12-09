// Signs in to the local VDYP stack with Business BCeID and saves the browser
// session for the user manual capture scripts.
//
//   cd frontend
//   npm run docs:login                            reuse the saved session when still valid
//   node scripts/user-manual/login.mjs --fresh    always sign in again
//
// When a sign-in is needed, it opens a visible browser and waits for the user
// to sign in there. The script never reads or types the credentials.
import { chromium } from 'playwright-core'

import { newSignedInContext } from './auth.mjs'
import { AUTH_STATE_PATH } from './config.mjs'

const fresh = process.argv.includes('--fresh')

const browser = await chromium.launch({ headless: false })
try {
  const { context, reusedSession } = await newSignedInContext(browser, {
    fresh,
    interactive: true,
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
