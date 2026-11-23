import { readFileSync } from 'node:fs';
import { afterAll, beforeAll, beforeEach, describe, it } from 'vitest';
import { assertFails, assertSucceeds, initializeTestEnvironment, type RulesTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, deleteDoc, doc, getDoc, getDocs, setDoc, updateDoc, type Firestore } from 'firebase/firestore';
import records from '../../shared/fixtures/logic/domain_records.json';

// The refusal cases R1 to R14 of the Exhibit Relay Firebase plan (R15 is the kit's job test in sync-walk.test.ts).
type Rec = Record<string, unknown>;
const wsId = '00000000-0000-4000-8000-000000000001';
const date = '2026-11-20T15:00:00.000Z';
const workspace = { id: wsId, schema_version: 1, name: 'Museum', revision: 1, created_at: date, updated_at: date };
const ws = `users/alice/workspaces/${wsId}`;
const P = {
  settings: `${ws}/settings/numbering`,
  cards: `${ws}/cards/card-1`,
  objects: `${ws}/objects/obj-1`,
  places: `${ws}/places/shelf-b2`,
  history: `${ws}/history/hist-1`,
};
const R = records as unknown as Record<keyof typeof P, Rec>;
const all = Object.keys(P) as (keyof typeof P)[];

const rulesFile = process.env.RULES_FILE ?? new URL('../../firebase/firestore.rules', import.meta.url);
const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8081').split(':');
let env: RulesTestEnvironment;
const as = (uid: string) => env.authenticatedContext(uid).firestore() as unknown as Firestore;
const guest = () => env.unauthenticatedContext().firestore() as unknown as Firestore;

async function seed(...keys: (keyof typeof P)[]) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore() as unknown as Firestore;
    await setDoc(doc(db, ws), workspace);
    for (const key of keys) await setDoc(doc(db, P[key]), R[key]);
  });
}

beforeAll(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-exhibit-relay',
    firestore: { rules: readFileSync(rulesFile, 'utf8'), host, port: Number(port) },
  });
});
afterAll(async () => { await env?.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

describe('allowed: the owner keeps the register', () => {
  it('creates, reads and lists every record, then deletes them', async () => {
    await seed();
    const db = as('alice');
    for (const key of all) await assertSucceeds(setDoc(doc(db, P[key]), R[key]));
    for (const key of all) await assertSucceeds(getDoc(doc(db, P[key])));
    for (const name of ['cards', 'objects', 'places', 'history']) await assertSucceeds(getDocs(collection(db, `${ws}/${name}`)));
    for (const key of all) await assertSucceeds(deleteDoc(doc(db, P[key])));
  });

  it('updates with the next revision: the pattern, a card, an object and a place', async () => {
    await seed(...all);
    const db = as('alice');
    await assertSucceeds(updateDoc(doc(db, P.settings), { pattern: 'lot.item', revision: 2 }));
    await assertSucceeds(updateDoc(doc(db, P.cards), { state: 'read', 'fields.description': { value: '', quote: '' }, revision: 2 }));
    await assertSucceeds(updateDoc(doc(db, P.objects), { status: 'approved', card_ids: [], place_id: null, revision: 2 }));
    await assertSucceeds(updateDoc(doc(db, P.places), { parent_id: null, revision: 2 }));
  });

  it('accepts an object with the most cards, 20', async () => {
    await seed();
    const card_ids = Array.from({ length: 20 }, (_, i) => `card-${i}`);
    await assertSucceeds(setDoc(doc(as('alice'), P.objects), { ...R.objects, card_ids }));
  });
});

describe('refused', () => {
  it('R1: a stranger cannot read, write or delete another person\'s records', async () => {
    await seed(...all);
    const bob = as('bob');
    for (const key of all) {
      await assertFails(getDoc(doc(bob, P[key])));
      await assertFails(setDoc(doc(bob, P[key]), R[key]));
      await assertFails(deleteDoc(doc(bob, P[key])));
    }
    await assertFails(getDocs(collection(bob, `${ws}/cards`)));
  });

  it('R2: a signed out person can neither read nor write', async () => {
    await seed(...all);
    for (const key of all) {
      await assertFails(getDoc(doc(guest(), P[key])));
      await assertFails(setDoc(doc(guest(), P[key]), R[key]));
    }
  });

  it('R3: unknown collections are denied', async () => {
    await seed('cards');
    const db = as('alice');
    await assertFails(setDoc(doc(db, `${ws}/donors/d1`), { name: 'x' }));
    await assertFails(setDoc(doc(db, `${P.cards}/pages/p1`), { text: 'x' }));
    await assertFails(getDoc(doc(db, `${ws}/donors/d1`)));
  });

  it('R4: any record with an unknown key, a missing key or another id is refused', async () => {
    await seed();
    const db = as('alice');
    for (const key of all) await assertFails(setDoc(doc(db, P[key]), { ...R[key], extra: true }));
    const { name: _n, ...noName } = R.objects;
    await assertFails(setDoc(doc(db, P.objects), noName));
    await assertFails(setDoc(doc(db, `${ws}/objects/obj-9`), R.objects));
    await assertFails(setDoc(doc(db, `${ws}/settings/other`), { ...R.settings, id: 'other' }));
    await assertFails(setDoc(doc(db, P.cards), { ...R.cards, fields: { ...(R.cards.fields as Rec), donor: { value: '', quote: '' } } }));
  });

  it('R5: a card holding the donor lines never reaches the cloud', async () => {
    await seed();
    await assertFails(setDoc(doc(as('alice'), P.cards), { ...R.cards, donor_text: 'Given by A. Lee' }));
  });

  it('R6: a card holding its picture never reaches the cloud', async () => {
    await seed();
    const db = as('alice');
    for (const field of ['photo_local_id', 'image', 'picture']) {
      await assertFails(setDoc(doc(db, P.cards), { ...R.cards, [field]: 'local-1' }));
    }
  });

  it('R7: code computes the missing proof: an object holding unknowns is refused', async () => {
    await seed('objects');
    const db = as('alice');
    await assertFails(setDoc(doc(db, `${ws}/objects/obj-2`), { ...R.objects, id: 'obj-2', unknowns: ['no card'] }));
    await assertFails(updateDoc(doc(db, P.objects), { unknowns: ['no card'], revision: 2 }));
  });

  it('R8: a card field with a value and an empty quote is refused', async () => {
    await seed();
    const db = as('alice');
    for (const field of ['number', 'object_name', 'date_received', 'description', 'location_note']) {
      await assertFails(setDoc(doc(db, P.cards), { ...R.cards, fields: { ...(R.cards.fields as Rec), [field]: { value: 'x', quote: '' } } }));
    }
  });

  it('R9: history is append only', async () => {
    await seed('history');
    const db = as('alice');
    await assertFails(updateDoc(doc(db, P.history), { new: 'approved' }));
    await assertFails(setDoc(doc(db, P.history), { ...R.history, old: 'changed' }));
  });

  it('R10: an update cannot change the creation time, and the revision steps by exactly 1', async () => {
    await seed('settings', 'cards', 'objects', 'places');
    const db = as('alice');
    for (const key of ['settings', 'cards', 'objects', 'places'] as const) {
      await assertFails(updateDoc(doc(db, P[key]), { created_at: '2026-11-21T00:00:00.000Z', revision: 2 }));
      await assertFails(updateDoc(doc(db, P[key]), { updated_at: '2026-11-21T00:00:00.000Z' }));
      await assertFails(updateDoc(doc(db, P[key]), { updated_at: '2026-11-21T00:00:00.000Z', revision: 3 }));
    }
  });

  it('R11: a value outside its list is refused', async () => {
    await seed();
    const db = as('alice');
    const bad: [keyof typeof P, Rec][] = [
      ['cards', { state: 'done' }], ['cards', { side: 'server' }],
      ['objects', { description_state: 'final' }], ['objects', { status: 'lost' }],
    ];
    for (const [key, change] of bad) await assertFails(setDoc(doc(db, P[key]), { ...R[key], ...change }));
  });

  it('R12: a transcript over 4,000 characters, more than 20 cards or a number over 40 characters is refused', async () => {
    await seed();
    const db = as('alice');
    await assertFails(setDoc(doc(db, P.cards), { ...R.cards, transcript: 'a'.repeat(4001) }));
    await assertFails(setDoc(doc(db, P.objects), { ...R.objects, card_ids: Array.from({ length: 21 }, (_, i) => `card-${i}`) }));
    await assertFails(setDoc(doc(db, P.objects), { ...R.objects, number: '1'.repeat(41) }));
    await assertSucceeds(setDoc(doc(db, P.cards), { ...R.cards, transcript: 'a'.repeat(4000) }));
  });

  it('R13: a place cannot sit inside itself', async () => {
    await seed('places');
    const db = as('alice');
    await assertFails(setDoc(doc(db, `${ws}/places/room-c`), { ...R.places, id: 'room-c', parent_id: 'room-c' }));
    await assertFails(updateDoc(doc(db, P.places), { parent_id: 'shelf-b2', revision: 2 }));
  });

  it('R14: while Delete my data runs, writes stop but cleanup deletes still work', async () => {
    await seed(...all);
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore() as unknown as Firestore, 'users/alice/deletion/marker'), { schema_version: 1, started_at: new Date() });
    });
    const db = as('alice');
    await assertFails(setDoc(doc(db, `${ws}/cards/card-2`), { ...R.cards, id: 'card-2' }));
    await assertFails(updateDoc(doc(db, P.objects), { status: 'approved', revision: 2 }));
    await assertFails(setDoc(doc(db, `${ws}/history/hist-2`), { ...R.history, id: 'hist-2' }));
    for (const key of all) await assertSucceeds(deleteDoc(doc(db, P[key])));
  });
});
