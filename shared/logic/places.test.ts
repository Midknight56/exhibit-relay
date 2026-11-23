import { expect, it } from 'vitest';
import records from '../fixtures/logic/domain_records.json';
import cases from '../fixtures/logic/place_cases.json';
import { moveObject, movePlace } from './places';
import { appendHistory } from './history';
import type { ObjectRecord } from './records';

const places = cases.places.map((place) => ({ ...records.places, ...place }));
const object = { ...records.objects, place_id: null } as ObjectRecord;

it('moves an object twice and records each old and new place', () => {
  const history = Object.freeze([]);
  const first = moveObject(object, places, cases.moves[0].place_id, cases.moves[0].change);
  expect(first).toMatchObject({ ok: true, object: { place_id: cases.moves[0].place_id }, history: cases.moves[0].history });
  if (!first.ok) throw new Error(first.reason);
  const afterFirst = Object.freeze(appendHistory(history, first.history));
  const second = moveObject(first.object, places, cases.moves[1].place_id, cases.moves[1].change);
  expect(second).toMatchObject({ ok: true, object: { place_id: cases.moves[1].place_id }, history: cases.moves[1].history });
  if (!second.ok) throw new Error(second.reason);
  expect(appendHistory(afterFirst, second.history)).toEqual(cases.moves.map(({ history }) => history));
  expect(second.object).toMatchObject({ ...object, place_id: cases.moves[1].place_id,
    updated_at: cases.moves[1].change.at, revision: object.revision + 2 });
  expect(object.place_id).toBeNull();
  expect(history).toEqual([]);
  expect(afterFirst).toEqual([cases.moves[0].history]);
});

it.each(cases.refusals)('refuses $id under $parent_id with $reason', ({ id, parent_id, reason }) => {
  expect(movePlace(places, id, parent_id, cases.moves[0].change.at)).toEqual({ ok: false, reason });
});

it('allows a branch to move to the top and rejects an unknown object destination', () => {
  expect(movePlace(places, 'box', null, cases.moves[0].change.at))
    .toMatchObject({ ok: true, place: { id: 'box', parent_id: null, revision: 2 } });
  expect(moveObject(object, places, 'missing', cases.moves[0].change)).toEqual({ ok: false, reason: 'unknown_place' });
});
