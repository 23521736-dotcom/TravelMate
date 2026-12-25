import { applicationDefault, deleteApp, initializeApp } from 'firebase-admin/app'
import { FieldPath, getFirestore } from 'firebase-admin/firestore'
import { parseArgs } from 'node:util'

const { values } = parseArgs({
  options: { project: { type: 'string' }, limit: { type: 'string', default: '100' }, all: { type: 'boolean' } }
})
const projectId = values.project
const limit = Number(values.limit)
if (!projectId || !Number.isInteger(limit) || limit < 1 || limit > 500) {
  throw new Error('Usage: node scripts/audit-trip-links.mjs --project PROJECT_ID [--limit 1..500 | --all]')
}

const token = process.env.TRAVELMATE_AUDIT_ACCESS_TOKEN
const credential = token
  ? { async getAccessToken() { return { access_token: token, expires_in: 600 } } }
  : applicationDefault()
const app = initializeApp({ projectId, credential })
const db = getFirestore(app)
const counts = {
  tripsChecked: 0, moreTrips: false, deleting: 0, missingOwnerId: 0,
  missingOwnerMembership: 0, incorrectOwnerMembership: 0, multipleOwners: 0,
  joinedMembers: 0, missingUserTripIndex: 0, incorrectUserTripIndex: 0,
  missingInviteCodes: 0, missingShareTokens: 0, invalidInvitationKeys: 0,
  conflictingInviteCodes: 0, conflictingShareTokens: 0, legacyRegistrations: 0,
  reverseIndexesChecked: 0, orphanUserTripIndexes: 0
}
const checkedTrips = new Set()
const joinedIndexPaths = new Set()

const validId = value => typeof value === 'string' && value.length > 0 && !value.includes('/')

async function auditTrip(row) {
  counts.tripsChecked++
  if (row.get('deleting') === true) counts.deleting++
  const id = row.id
  if (values.all) checkedTrips.add(id)
  const owner = row.get('userId')
  if (!validId(owner)) counts.missingOwnerId++
  const roster = await db.collection('tripMembers').doc(id).collection('members')
    .select('status', 'role').get()
  const ownerRow = roster.docs.find(member => member.id === owner)
  if (validId(owner)) {
    if (!ownerRow) counts.missingOwnerMembership++
    else if (ownerRow.get('status') !== 'JOINED' || ownerRow.get('role') !== 'OWNER') {
      counts.incorrectOwnerMembership++
    }
  }
  const joined = roster.docs.filter(member => member.get('status') === 'JOINED')
  if (joined.filter(member => member.get('role') === 'OWNER').length > 1) counts.multipleOwners++
  counts.joinedMembers += joined.length
  for (let offset = 0; offset < joined.length; offset += 100) {
    const indexes = joined.slice(offset, offset + 100)
      .map(member => db.collection('userTrips').doc(member.id).collection('trips').doc(id))
    if (values.all) indexes.forEach(index => joinedIndexPaths.add(index.path))
    for (const index of await db.getAll(...indexes, { fieldMask: ['tripId'] })) {
      if (!index.exists) counts.missingUserTripIndex++
      else if (index.get('tripId') !== id) counts.incorrectUserTripIndex++
    }
  }
  for (const [field, collection, missing, conflict] of [
    ['inviteCode', 'inviteCodes', 'missingInviteCodes', 'conflictingInviteCodes'],
    ['shareToken', 'shareTokens', 'missingShareTokens', 'conflictingShareTokens']
  ]) {
    const key = row.get(field)
    if (!key) continue
    if (!validId(key)) {
      counts.invalidInvitationKeys++
      continue
    }
    const [entry] = await db.getAll(db.collection(collection).doc(key), { fieldMask: ['tripId', 'disabled'] })
    if (!entry.exists) counts[missing]++
    else if (entry.get('tripId') !== id || (entry.get('disabled') === true) !== (row.get('deleting') === true)) {
      counts[conflict]++
    }
  }
}

async function scanPages(query, visit) {
  let cursor
  while (true) {
    const page = await (cursor ? query.startAfter(cursor) : query).limit(100).get()
    for (const row of page.docs) await visit(row)
    if (page.size < 100) return
    cursor = page.docs.at(-1)
  }
}

try {
  const trips = db.collection('trips').select('userId', 'deleting', 'inviteCode', 'shareToken')
    .orderBy(FieldPath.documentId())
  if (values.all) {
    await scanPages(trips, auditTrip)
    await scanPages(db.collectionGroup('trips').orderBy(FieldPath.documentId()).select('tripId'), row => {
      const [collection, , child, id] = row.ref.path.split('/')
      if (collection !== 'userTrips' || child !== 'trips' || !id) return
      counts.reverseIndexesChecked++
      if (!checkedTrips.has(id) || !joinedIndexPaths.has(row.ref.path)) counts.orphanUserTripIndexes++
    })
  } else {
    const sample = await trips.limit(limit + 1).get()
    counts.moreTrips = sample.size > limit
    for (const row of sample.docs.slice(0, limit)) await auditTrip(row)
  }
  counts.legacyRegistrations = (await db.collection('pending_registrations').count().get()).data().count
  console.log(JSON.stringify(counts, null, 2))
} catch (error) {
  console.error(`Audit failed (${error.code ?? error.name}). Verify the project, permissions and connection.`)
  process.exitCode = 1
} finally {
  await db.terminate()
  await deleteApp(app)
}
