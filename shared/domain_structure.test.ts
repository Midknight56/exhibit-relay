import { readFileSync } from 'node:fs';
import Ajv2020 from 'ajv/dist/2020.js';
import addFormats from 'ajv-formats';
import { describe, expect, it } from 'vitest';
import { checkCollectionsTable } from './logic/collections';
import collections from './tables/collections.domain.json';
import deviceOnly from './tables/device_only.json';
import records from './fixtures/logic/domain_records.json';

const names: Record<string, string> = { settings: 'settings', cards: 'card', objects: 'object', places: 'place', history: 'history' };
const read = (path: string) => JSON.parse(readFileSync(new URL(`schemas/${path}`, import.meta.url), 'utf8'));
const ajv = new Ajv2020({ strict: true, allErrors: true });
addFormats(ajv);
for (const path of ['domain_enums.json', ...Object.values(names).map((n) => `${n}.schema.json`)]) ajv.addSchema(read(path));
const valid = (schema: string, value: unknown) => ({ ok: ajv.validate(schema, value), errors: ajv.errorsText() });
const r = records as Record<string, Record<string, unknown>>;

describe('Exhibit Relay records', () => {
  it('keeps settings, cards, objects, places and history at the workspace level', () => {
    const table = checkCollectionsTable(collections, deviceOnly);
    expect(Object.keys(table)).toEqual(['settings', 'cards', 'objects', 'places', 'history']);
    expect(table.objects.derived).toEqual(['unknowns']);
  });

  it('accepts the cloud copy of each record', () => {
    for (const [key, name] of Object.entries(names)) {
      const { ok, errors } = valid(`${name}.schema.json`, r[key]);
      expect(ok, `${key}: ${errors}`).toBe(true);
    }
  });

  it('lists every device only field in the card schema, and none in the cloud samples', () => {
    const props = Object.keys(read('card.schema.json').properties);
    for (const field of deviceOnly) expect(props).toContain(field);
    const cloud = JSON.stringify(records);
    for (const field of deviceOnly) expect(cloud).not.toContain(`"${field}"`);
  });

  it('refuses a value with no quote, 21 linked cards and an unknown status', () => {
    const card = r.cards as { fields: Record<string, unknown> };
    expect(valid('card.schema.json', { ...card, fields: { ...card.fields, number: { value: '1987.12.3', quote: '' } } }).ok).toBe(false);
    const ids = Array.from({ length: 21 }, (_, i) => `card-${i}`);
    expect(valid('object.schema.json', { ...r.objects, card_ids: ids }).ok).toBe(false);
    expect(valid('object.schema.json', { ...r.objects, status: 'lost' }).ok).toBe(false);
  });
});
