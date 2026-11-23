import { expect, it } from 'vitest';
import records from '../fixtures/logic/domain_records.json';
import { objectUnknowns } from './unknowns';
import type { CardRecord } from './records';

const card = records.cards as CardRecord;

it('returns missing proof in enum order and ignores dangling links', () => {
  const object = { card_ids: ['missing-card'], place_id: 'missing-place' };
  expect(objectUnknowns(object, [card], [records.places]))
    .toEqual(['no_card', 'no_date', 'no_place', 'no_donor_line']);
  expect(objectUnknowns({ ...object, place_id: null }, [], []))
    .toEqual(['no_card', 'no_date', 'no_place', 'no_donor_line']);
});

it('checks only linked cards and allows the date and donor proof on different cards', () => {
  const undated = { ...card, id: 'undated', fields: { ...card.fields, date_received: { value: '', quote: '' } } };
  const dated = { ...card, id: 'dated', donor_present: false };
  const object = { card_ids: ['undated', 'dated', 'missing-card'], place_id: records.places.id };
  expect(objectUnknowns(object, [undated, dated], [records.places])).toEqual([]);
  expect(objectUnknowns(object, [undated], [records.places])).toEqual(['no_date']);
  expect(objectUnknowns(object, [dated], [records.places])).toEqual(['no_donor_line']);
  expect(objectUnknowns({ ...object, place_id: null }, [undated, dated], [records.places])).toEqual(['no_place']);
});