import { after, before, test } from 'node:test'
import { readFileSync } from 'node:fs'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { fileURLToPath } from 'node:url'
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing'
import { doc, getDoc, setDoc, updateDoc, writeBatch, deleteDoc, deleteField } from 'firebase/firestore'

const projectId = 'demo-travelmate-integrity'
let env
const docAt = (db, path) => doc(db, path)
const trip = 'trips/sample'
const member = uid => 'tripMembers/sample/members/' + uid
const index = uid => 'userTrips/' + uid + '/trips/sample'
const memberData = (uid, role) => ({ userId: uid, tripId: 'sample', role, status: 'JOINED' })
const as = uid => env.authenticatedContext(uid).firestore()

before(async () => {
  if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error('Run with Firestore Emulator Suite')
  env = await initializeTestEnvironment({
    projectId,
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8').replace(/^\uFEFF/u, '') }
  })
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore()
    const batch = writeBatch(db)
    batch.set(docAt(db, trip), { id: 'sample', userId: 'owner', name: 'Fixture', inviteCode: 'LOCAL01', shareToken: 'local-token', galleryUrls: [], itinerary: [], unknownField: 'keep' })
    batch.set(docAt(db, 'inviteCodes/LOCAL01'), { tripId: 'sample' })
    for (const [uid, role] of [['owner', 'OWNER'], ['editor', 'EDITOR'], ['viewer', 'VIEWER']]) {
      batch.set(docAt(db, member(uid)), memberData(uid, role))
      batch.set(docAt(db, index(uid)), { tripId: 'sample' })
    }
    batch.set(docAt(db, 'users/owner'), { uid: 'owner', email: 'local@example.invalid', cccdNumber: 'fixture' })
    batch.set(docAt(db, 'users/owner/private/identity'), { cccdNumber: 'fixture' })
    await batch.commit()
  })
})
after(async () => { await env?.cleanup() })

test('only members can read trips, and editors patch without removing unrelated fields', async () => {
  await assertFails(getDoc(docAt(as('outsider'), trip)))
  await assertSucceeds(getDoc(docAt(as('viewer'), trip)))
  await assertFails(updateDoc(docAt(as('viewer'), trip), { name: 'Blocked' }))
  await assertSucceeds(updateDoc(docAt(as('editor'), trip), { name: 'Renamed' }))
  await assertFails(updateDoc(docAt(as('editor'), trip), { visibility: 'link' }))
  await assertSucceeds(updateDoc(docAt(as('owner'), trip), { name: 'Renamed together', visibility: 'private' }))
  const current = await getDoc(docAt(as('owner'), trip))
  if (current.data().unknownField !== 'keep') throw new Error('Metadata must be preserved')
})

test('joining requires valid invitation and the index in the same batch', async () => {
  const db = as('guest')
  const data = { ...memberData('guest', 'VIEWER'), invitationCollection: 'inviteCodes', invitationCode: 'LOCAL01' }
  await assertFails(setDoc(docAt(db, member('guest')), data))
  const invalid = writeBatch(db)
  invalid.set(docAt(db, member('guest')), { ...data, invitationCode: 'BAD_CODE' })
  invalid.set(docAt(db, index('guest')), { tripId: 'sample' })
  await assertFails(invalid.commit())
  const valid = writeBatch(db)
  valid.set(docAt(db, member('guest')), data)
  valid.set(docAt(db, index('guest')), { tripId: 'sample' })
  await assertSucceeds(valid.commit())
  await assertSucceeds(getDoc(docAt(db, trip)))
})

test('ownership requires coordinated trip and role changes', async () => {
  const db = as('owner')
  await assertFails(updateDoc(docAt(as('editor'), trip), { userId: 'editor' }))
  await assertFails(updateDoc(docAt(db, member('editor')), { role: 'OWNER' }))
  const change = writeBatch(db)
  change.update(docAt(db, member('owner')), { role: 'EDITOR' })
  change.update(docAt(db, member('editor')), { role: 'OWNER' })
  change.update(docAt(db, trip), { userId: 'editor' })
  const notification = 'notifications/editor/items/ownership-changed'
  change.set(docAt(db, notification), { userId: 'editor', type: 'role_change', tripId: 'sample' })
  await assertSucceeds(change.commit())
  await assertSucceeds(getDoc(docAt(as('editor'), notification)))
})

test('leaving removes both the member and their trip index', async () => {
  const db = as('guest')
  await assertFails(deleteDoc(docAt(db, member('guest'))))
  await assertFails(deleteDoc(docAt(db, index('guest'))))
  const leave = writeBatch(db)
  leave.delete(docAt(db, member('guest')))
  leave.delete(docAt(db, index('guest')))
  await assertSucceeds(leave.commit())
  await assertFails(getDoc(docAt(db, trip)))
})

test('a pending trip deletion blocks new linked records and supports cleanup', async () => {
  const owner = as('editor')
  const expense = 'expenses/test-row'
  await assertSucceeds(setDoc(docAt(owner, expense), { id: 'test-row', userId: 'editor', amount: 12.5, tripId: 'sample' }))
  await assertSucceeds(updateDoc(docAt(owner, trip), { deleting: true }))
  await assertFails(setDoc(docAt(owner, 'expenses/new-row'), { id: 'new-row', userId: 'editor', amount: 1, tripId: 'sample' }))
  await assertFails(setDoc(docAt(owner, 'trips/sample/photos/new-photo'), { tripId: 'sample', state: 'UPLOADING' }))
  await assertSucceeds(deleteDoc(docAt(owner, expense)))
  const cleanup = writeBatch(owner)
  for (const uid of ['owner', 'viewer', 'editor']) {
    cleanup.delete(docAt(owner, member(uid)))
    cleanup.delete(docAt(owner, index(uid)))
  }
  cleanup.delete(docAt(owner, 'inviteCodes/LOCAL01'))
  cleanup.delete(docAt(owner, trip))
  await assertSucceeds(cleanup.commit())
})

test('profile identity belongs to its account and the obsolete registration collection is closed', async () => {
  await assertSucceeds(getDoc(docAt(as('owner'), 'users/owner/private/identity')))
  await assertFails(getDoc(docAt(as('editor'), 'users/owner/private/identity')))
  await assertFails(getDoc(docAt(as('editor'), 'users/owner')))
  await assertFails(setDoc(docAt(as('owner'), 'pending_registrations/fixture'), { test: true }))
  await assertFails(updateDoc(docAt(as('owner'), 'users/owner'), { cccdGender: 'fixture' }))
  await assertSucceeds(updateDoc(docAt(as('owner'), 'users/owner'), { cccdNumber: deleteField() }))
  await assertSucceeds(updateDoc(docAt(as('owner'), 'users/owner'), { photoUrl: 'https://example.invalid/avatar.jpg' }))
  await assertFails(updateDoc(docAt(as('editor'), 'users/owner'), { photoUrl: 'https://example.invalid/other.jpg' }))
})

test('review content and the author index are saved together', async () => {
  const db = as('viewer')
  const publicRef = docAt(db, 'reviews/place/items/review1')
  const ownRef = docAt(db, 'user_reviews/viewer/items/review1')
  const review = { id: 'review1', userId: 'viewer', destinationId: 'place', rating: 5 }
  await assertFails(setDoc(publicRef, review))
  const create = writeBatch(db)
  create.set(publicRef, review)
  create.set(ownRef, review)
  await assertSucceeds(create.commit())
  await assertFails(deleteDoc(publicRef))
  const marker = docAt(db, 'users/viewer/reviewDeletes/review1')
  await assertSucceeds(setDoc(marker, { destinationId: 'place', completed: false }))
  const remove = writeBatch(db)
  remove.delete(publicRef)
  remove.delete(ownRef)
  remove.update(marker, { completed: true })
  await assertSucceeds(remove.commit())
  const retry = writeBatch(db)
  retry.set(publicRef, review)
  retry.set(ownRef, review)
  await assertFails(retry.commit())
})

test('place snapshots are account-scoped and require the matching favorite ID', async () => {
  const db = as('owner')
  const profile = docAt(db, 'users/owner')
  const place = docAt(db, 'users/owner/savedPlaces/goong_fixture')
  const snapshot = { id: 'goong_fixture', name: 'Fixture', latitude: 21, longitude: 105 }
  await assertFails(setDoc(place, snapshot))
  const batch = writeBatch(db)
  batch.update(profile, { wishlistIds: ['goong_fixture'] })
  batch.set(place, snapshot)
  await assertSucceeds(batch.commit())
  await assertFails(getDoc(docAt(as('viewer'), 'users/owner/savedPlaces/goong_fixture')))
  const remove = writeBatch(db)
  remove.update(profile, { wishlistIds: [] })
  remove.delete(place)
  await assertSucceeds(remove.commit())
})

test('a member and expense can be created transactionally when their IDs are unused', async () => {
  const db = as('creator')
  const id = 'new-trip'
  const ref = docAt(db, 'trips/' + id)
  await assertSucceeds(getDoc(ref))
  const batch = writeBatch(db)
  batch.set(ref, { id, userId: 'creator', name: 'New private trip', inviteCode: 'LOCAL02', galleryUrls: [] })
  batch.set(docAt(db, 'tripMembers/' + id + '/members/creator'),
    { userId: 'creator', tripId: id, role: 'OWNER', status: 'JOINED' })
  batch.set(docAt(db, 'userTrips/creator/trips/' + id), { tripId: id })
  batch.set(docAt(db, 'inviteCodes/LOCAL02'), { tripId: id })
  await assertSucceeds(batch.commit())
  const expense = docAt(db, 'expenses/new-from-transaction')
  await assertSucceeds(getDoc(expense))
  await assertSucceeds(setDoc(expense, { id: 'new-from-transaction', userId: 'creator', amount: 12.5, tripId: id }))
})

test('shortlist changes preserve the trip, hotel and author links', async () => {
  const tripId = 'new-trip'
  const path = `trips/${tripId}/stays/shortlist-fixture`
  const db = as('creator')
  const stay = {
    tripId, placeId: 'hotel-fixture', createdBy: 'creator', status: 'shortlist',
    checkInAt: 1000, checkOutAt: 2000, guests: 2, rooms: 1, notes: '', updatedAt: 100
  }
  await assertSucceeds(setDoc(docAt(db, path), stay))
  await assertFails(getDoc(docAt(as('outsider'), path)))
  await assertFails(updateDoc(docAt(db, path), { tripId: 'other-trip' }))
  await assertFails(updateDoc(docAt(db, path), { placeId: 'other-hotel' }))
  await assertSucceeds(updateDoc(docAt(db, path), { notes: 'Updated shortlist', updatedAt: 200 }))
  await assertSucceeds(deleteDoc(docAt(db, path)))
})

test('the rollout audit detects missing legacy links without modifying the trip', async () => {
  const id = 'legacy-audit'
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore()
    await setDoc(docAt(db, `trips/${id}`), {
      id, userId: 'legacy-owner', inviteCode: 'LEGACYONLY', shareToken: 'missing-share', label: 'keep'
    })
    await setDoc(docAt(db, `tripMembers/${id}/members/legacy-viewer`), {
      userId: 'legacy-viewer', tripId: id, role: 'VIEWER', status: 'JOINED'
    })
    await setDoc(docAt(db, 'userTrips/legacy-viewer/trips/removed-trip'), { tripId: 'removed-trip' })
  })
  const { stdout } = await promisify(execFile)(process.execPath, [
    fileURLToPath(new URL('../scripts/audit-trip-links.mjs', import.meta.url)), '--project', projectId, '--all'
  ])
  const counts = JSON.parse(stdout)
  if (counts.missingOwnerMembership !== 1 || counts.missingUserTripIndex !== 1 ||
      counts.missingInviteCodes !== 1 || counts.missingShareTokens !== 1 ||
      counts.orphanUserTripIndexes !== 1) throw new Error('Audit missed a legacy link')
  await env.withSecurityRulesDisabled(async context => {
    const db = context.firestore()
    const trip = await getDoc(docAt(db, `trips/${id}`))
    const invite = await getDoc(docAt(db, 'inviteCodes/LEGACYONLY'))
    if (trip.data().label !== 'keep' || invite.exists()) throw new Error('Read-only audit modified legacy data')
  })
})
