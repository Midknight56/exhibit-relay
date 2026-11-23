import Ajv2020 from 'ajv/dist/2020.js';
import { expect, it } from 'vitest';
import box from '../fixtures/intake/box.json';
import expected from '../fixtures/intake/expected.json';
import samples from '../fixtures/logic/domain_records.json';
import cardSchema from '../schemas/card.schema.json';
import objectSchema from '../schemas/object.schema.json';
import placeSchema from '../schemas/place.schema.json';
import enums from '../schemas/domain_enums.json';
import { checkField } from './cardValues';
import { duplicateGroups } from './duplicates';
import { objectUnknowns } from './unknowns';
import { exportJson, importJson } from './roundTrip';
import type { WorkspaceRecords } from './records';

const { cards, objects, places } = box as Pick<WorkspaceRecords, 'cards' | 'objects' | 'places'>;
const ajv = new Ajv2020({ strict: true, allErrors: true });
ajv.addSchema([enums, cardSchema, objectSchema, placeSchema]);

it('has 60 intake objects and validates every card, object and place against its schema', () => {
  expect(objects).toHaveLength(60);
  for (const [schema, rows] of [[cardSchema, cards], [objectSchema, objects], [placeSchema, places]] as const) {
    expect(new Set(rows.map(({ id }) => id)).size).toBe(rows.length);
    for (const row of rows) expect(ajv.validate(schema.$id, row), row.id + ': ' + ajv.errorsText()).toBe(true);
  }
  for (const card of cards) {
    for (const field of Object.values(card.fields)) expect(checkField(card.transcript, field)).toEqual(field);
  }
});

it('finds exactly the seeded duplicate groups and unknowns', () => {
  const groups = duplicateGroups(objects);
  expect(groups).toEqual(expected.duplicates);
  expect(groups.length).toBeGreaterThanOrEqual(6);
  expect(groups.map(({ kind }) => kind)).toEqual(expect.arrayContaining(['exact', 'near']));
  expect(groups.map(({ number }) => number)).toContain('2026.14.3');
  const unknowns = objects.map((object) => ({ id: object.id, missing: objectUnknowns(object, cards, places) }));
  expect(unknowns.filter(({ missing }) => missing.length)).toEqual(expected.unknowns);
  const allKinds = unknowns.flatMap(({ missing }) => missing);
  for (const kind of ['no_card', 'no_date', 'no_place', 'no_donor_line']) {
    expect(allKinds.filter((item) => item === kind).length).toBeGreaterThanOrEqual(4);
  }
  expect(unknowns.some(({ missing }) => missing.length === 0)).toBe(true);
});

it('includes the six-card journey and preserves the full box on export and import', () => {
  const journeyCards = cards.filter(({ id }) => expected.journey.card_ids.includes(id));
  const journeyObjects = objects.filter(({ id }) => expected.journey.object_ids.includes(id));
  expect(journeyCards).toHaveLength(6);
  expect(journeyObjects).toHaveLength(6);
  expect(journeyCards.filter(({ fields }) => !fields.date_received.value)).toHaveLength(1);
  expect(duplicateGroups(journeyObjects)).toEqual([expect.objectContaining({ kind: 'exact', object_ids: expected.journey.duplicate_ids })]);
  expect(journeyObjects.filter((object) => objectUnknowns(object, journeyCards, places).includes('no_date')).map(({ id }) => id))
    .toEqual(expected.journey.undated_ids);
  const reviewed = journeyObjects.map((object) => ({
    ...object,
    number: object.id === expected.journey.duplicate_ids[1] ? expected.journey.fixed_number : object.number,
    status: 'approved' as const,
  }));
  expect(duplicateGroups(reviewed)).toEqual([]);
  const reviewedIds = new Map(reviewed.map((object) => [object.id, object]));
  const workspace = { cards, objects: objects.map((object) => reviewedIds.get(object.id) ?? object), places,
    settings: [samples.settings as WorkspaceRecords['settings'][number]], history: [samples.history] };
  const exported = exportJson(workspace);
  const imported = importJson(exported);
  expect(imported.objects).toHaveLength(60);
  expect(imported.objects.filter(({ id }) => reviewedIds.has(id))).toEqual(reviewed);
  expect(exportJson(imported)).toBe(exported);
});