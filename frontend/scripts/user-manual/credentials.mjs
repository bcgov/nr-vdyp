// Reads the Business BCeID credentials for the user manual sign-in.
//
// The credentials come from the environment variables in ENV when they are
// set. Otherwise, when the script runs in an interactive terminal and the
// caller allows it, the user types them: the user name is shown, the password
// is not. They are kept in memory only, and never written to disk or to the
// console.
import { createInterface } from 'node:readline/promises'
import { stdin, stdout } from 'node:process'

import { ENV } from './config.mjs'

const ENTER = new Set(['\r', '\n'])
const CTRL_C = '\u0003'
const CTRL_D = '\u0004'
const BACKSPACE = new Set(['\b', '\u007f'])

/** Shown when a sign-in is needed but the script cannot ask for credentials. */
export const SESSION_EXPIRED_MESSAGE =
  'The saved sign-in session has expired or is missing. Run "npm run docs:login" in frontend/ to sign in. See docs/user-manual/CONTRIBUTING.md.'

const fromEnv = (name) => {
  const value = process.env[name]
  return typeof value === 'string' && value.trim() !== '' ? value : null
}

const askVisible = async (question) => {
  const prompt = createInterface({ input: stdin, output: stdout })
  try {
    return (await prompt.question(question)).trim()
  } finally {
    prompt.close()
  }
}

/** Reads a line from the terminal without echoing it. */
const askHidden = (question) =>
  new Promise((resolve, reject) => {
    stdout.write(question)
    const wasRaw = stdin.isRaw
    stdin.setRawMode(true)
    stdin.setEncoding('utf8')
    stdin.resume()
    let value = ''
    const finish = (error) => {
      stdin.off('data', onData)
      stdin.setRawMode(wasRaw)
      stdin.pause()
      stdout.write('\n')
      if (error) reject(error)
      else resolve(value)
    }
    const onData = (chunk) => {
      for (const char of chunk) {
        if (ENTER.has(char)) return finish()
        if (char === CTRL_C || char === CTRL_D) {
          return finish(new Error('Sign-in cancelled.'))
        }
        if (BACKSPACE.has(char)) value = value.slice(0, -1)
        else if (char >= ' ') value += char
      }
    }
    stdin.on('data', onData)
  })

/**
 * Returns the user name and password for the sign-in.
 *
 * @param {{ prompt?: boolean }} [options] prompt allows asking in the terminal
 *   for a value that the environment does not supply
 * @returns {Promise<{ username: string, password: string }>}
 */
export const readCredentials = async (options = {}) => {
  let username = fromEnv(ENV.USERNAME)
  let password = fromEnv(ENV.PASSWORD)
  if (username && password) return { username, password }

  if (!options.prompt || !stdin.isTTY || !stdout.isTTY) {
    throw new Error(SESSION_EXPIRED_MESSAGE)
  }
  console.log('Sign in with the Business BCeID account for the user manual.')
  username ??= await askVisible('Business BCeID user name: ')
  password ??= await askHidden('Password (not shown): ')
  if (!username || !password) {
    throw new Error('A user name and a password are both required.')
  }
  return { username, password }
}
