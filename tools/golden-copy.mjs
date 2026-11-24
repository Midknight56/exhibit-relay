// Writes shared/fixtures/copy/golden_copy.json: the one saved copy format that web, Android and iPhone must each
// open and then save again byte for byte. The file is canonical JSON (keys sorted, no spaces), the same text the
// sha256 is taken over, with the sha256 member added in its sorted place.
// Run: node tools/golden-copy.mjs
import { createHash } from 'node:crypto';
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const appId = JSON.parse(await import('node:fs').then((fs) => fs.readFileSync(join(root, 'shared/tables/app.json'), 'utf8'))).app_id;

export function canonical(v) {
  if (v === null || typeof v !== 'object') return JSON.stringify(v);
  if (Array.isArray(v)) return `[${v.map(canonical).join(',')}]`;
  return `{${Object.keys(v).filter((k) => v[k] !== undefined).sort().map((k) => `${JSON.stringify(k)}:${canonical(v[k])}`).join(',')}}`;
}

const at = '2026-11-20T15:00:00.000Z';
const later = '2026-11-21T09:30:00.000Z';
const W = '6f1c2a8e-3b4d-4e5f-8a9b-0c1d2e3f4a5b';
const C1 = '1a2b3c4d-5e6f-4a1b-8c2d-3e4f5a6b7c8d';
const C2 = '2b3c4d5e-6f7a-4b2c-9d3e-4f5a6b7c8d9e';
const O1 = '3c4d5e6f-7a8b-4c3d-ae4f-5a6b7c8d9e0f';
const PL = '4d5e6f7a-8b9c-4d4e-bf5a-6b7c8d9e0f1a';
const H1 = '5e6f7a8b-9cad-4e5f-8a6b-7c8d9e0f1a2b';
const H2 = '6f7a8b9c-adbe-4f6a-9b7c-8d9e0f1a2b3c';
const P1 = '7a8b9cad-becf-4a7b-8c8d-9e0f1a2b3c4d';
const P2 = '8b9cadbe-cfd0-4b8c-9d9e-0f1a2b3c4d5e';
const field = (value, quote = value) => ({ value, quote });
const blank = field('');

// A 1 x 1 PNG and the first bytes of a JPEG: the type is read from the first bytes on phones that keep only bytes.
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64');
const jpeg = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0xff, 0xd9]);

const ws = `workspaces/${W}`;
const contents = {
  format: 'exhibit-relay-copy/1',
  app: appId,
  made_on: '2026-11-22T10:15:00.000Z',
  workspace: { id: W, schema_version: 1, name: 'Harbour museum', revision: 3, created_at: at, updated_at: later },
  register: {
    records: [
      { key: `${ws}/cards/${C1}`, value: {
        id: C1, transcript: 'No. 1987.12.3\nBrass ship lantern\nShelf B2',
        fields: { number: field('1987.12.3', 'No. 1987.12.3'), object_name: field('Brass ship lantern'), date_received: blank, description: blank, location_note: field('Shelf B2') },
        donor_present: false, state: 'approved', side: 'device', model: 'on-device', at, created_at: at, updated_at: at, revision: 1, photo_local_id: P1,
      } },
      { key: `${ws}/history/${H1}`, value: { id: H1, target: C1, action: 'field_approve', old: 'read', new: 'approved', at } },
      { key: `${ws}/history/${H2}`, value: { id: H2, target: O1, action: 'link_card', old: '', new: C1, at } },
      { key: `${ws}/objects/${O1}`, value: {
        id: O1, number: '1987.12.3', name: 'Brass ship lantern', description: 'A brass lantern with a glass cover. "Kept dry."',
        description_state: 'approved', status: 'approved', card_ids: [C1], place_id: PL, unknowns: null, created_at: at, updated_at: later, revision: 2,
      } },
      { key: `${ws}/places/${PL}`, value: { id: PL, label: 'Shelf B2', parent_id: null, created_at: at, updated_at: at, revision: 1 } },
      { key: `${ws}/settings/numbering`, value: { id: 'numbering', pattern: 'year.lot.item', created_at: at, updated_at: at, revision: 1 } },
    ],
    drafts: [
      { key: `draft:${ws}/cards/${C2}`, value: {
        id: C2, transcript: '1990.4.1\nPaper fan, café stock\nGiven by Sample Person',
        fields: { number: blank, object_name: blank, date_received: blank, description: blank, location_note: blank },
        donor_present: true, state: 'new', side: 'typed', model: null, at, created_at: at, updated_at: at, revision: 1,
        photo_local_id: P2, donor_text: 'Given by Sample Person',
      } },
    ],
    pictures: [
      { key: `picture:${P1}`, value: { type: 'image/png', base64: png.toString('base64') } },
      { key: `picture:${P2}`, value: { type: 'image/jpeg', base64: jpeg.toString('base64') } },
    ],
  },
};
const sha256 = createHash('sha256').update(canonical(contents), 'utf8').digest('hex');
const out = join(root, 'shared/fixtures/copy/golden_copy.json');
mkdirSync(dirname(out), { recursive: true });
writeFileSync(out, canonical({ ...contents, sha256 }));
console.log(`wrote ${out} sha256 ${sha256}`);
