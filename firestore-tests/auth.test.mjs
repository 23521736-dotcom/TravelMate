import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { test } from 'node:test'
import { deleteApp, initializeApp } from 'firebase/app'
import {
  applyActionCode, confirmPasswordReset, connectAuthEmulator, createUserWithEmailAndPassword,
  deleteUser, getAuth, reload, sendEmailVerification, sendPasswordResetEmail,
  signInWithEmailAndPassword, signOut
} from 'firebase/auth'

const projectId = 'demo-travelmate-integrity'
const host = process.env.FIREBASE_AUTH_EMULATOR_HOST

test('verifies a test email and resets its password using the local Auth emulator', async () => {
  assert.match(host ?? '', /^(localhost|127\.0\.0\.1):\d+$/)
  const base = `http://${host}`
  const app = initializeApp({ projectId, apiKey: 'emulator-only' }, 'auth-local-test')
  const auth = getAuth(app)
  connectAuthEmulator(auth, base, { disableWarnings: true })
  const email = `qa-${randomUUID()}@example.invalid`
  const initialPassword = `${randomUUID()}aA!`
  const newPassword = `${randomUUID()}bB!`
  const latestCode = async requestType => {
    const response = await fetch(`${base}/emulator/v1/projects/${projectId}/oobCodes`)
    assert.equal(response.status, 200)
    const { oobCodes } = await response.json()
    const matching = oobCodes.find(item => item.email === email && item.requestType === requestType)
    assert.ok(matching?.oobCode, 'Local action code is missing')
    return matching.oobCode
  }

  try {
    const { user } = await createUserWithEmailAndPassword(auth, email, initialPassword)
    assert.equal(user.emailVerified, false)
    await sendEmailVerification(user)
    await applyActionCode(auth, await latestCode('VERIFY_EMAIL'))
    await reload(user)
    assert.equal(user.emailVerified, true)
    await signOut(auth)
    await sendPasswordResetEmail(auth, email)
    await confirmPasswordReset(auth, await latestCode('PASSWORD_RESET'), newPassword)
    await assert.rejects(signInWithEmailAndPassword(auth, email, initialPassword))
    const signedIn = await signInWithEmailAndPassword(auth, email, newPassword)
    assert.equal(signedIn.user.uid, user.uid)
    await deleteUser(signedIn.user)
  } finally {
    await deleteApp(app)
  }
})
