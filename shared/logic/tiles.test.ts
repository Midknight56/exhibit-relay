import { expect, it } from 'vitest';
import samples from '../fixtures/logic/domain_records.json';
import { workspaceTiles } from './tiles';
import type { CardRecord, ObjectRecord } from './records';

it('counts waiting cards, records in review, groups and objects with unknowns', () => {
  const card = samples.cards as CardRecord;
  const object = samples.objects as ObjectRecord;
  expect(workspaceTiles({
    cards: [card, { ...card, id: 'new', state: 'new' }, { ...card, id: 'read', state: 'read' }],
    objects: [
      { ...object, id: 'a', status: 'draft', card_ids: [] },
      { ...object, id: 'b', status: 'reviewed', place_id: null },
      { ...object, id: 'c', status: 'approved' },
    ],
    places: [samples.places],
  })).toEqual({ cards_waiting: 2, records_in_review: 2, duplicates_to_check: 1, unknowns: 2 });
  expect(workspaceTiles({ cards: [], objects: [], places: [] }))
    .toEqual({ cards_waiting: 0, records_in_review: 0, duplicates_to_check: 0, unknowns: 0 });
});