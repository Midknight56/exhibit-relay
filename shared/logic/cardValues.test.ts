import { expect, it } from 'vitest';
import cases from '../fixtures/logic/card_value_cases.json';
import { checkField } from './cardValues';

it.each(cases)('$name', ({ transcript, proposed, expected }) => {
  expect(checkField(transcript, proposed)).toEqual(expected);
});

it('uses the number prefix when an accession number looks like an ISO date', () => {
  const field = { value: '2026-04-03', quote: 'No. 2026.4.3' };
  expect(checkField('Intake No. 2026.4.3', field)).toEqual(field);
});
