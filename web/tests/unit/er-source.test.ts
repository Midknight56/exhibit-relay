import { expect, it } from 'vitest';
import intake from '@shared/fixtures/intake/box.json';
import type { CardRecord, ObjectRecord } from '@shared/logic/records';
import { recordSources } from '../../src/logic/desk';

it('shows the full card line for each sourced field and identifies a typed field', () => {
  const original = intake.cards[0]! as CardRecord;
  const card: CardRecord = {
    ...original, state: 'approved',
    fields: { ...original.fields, description: { value: 'Hand entered text', quote: '' } },
  };
  const object = intake.objects[0]! as ObjectRecord;
  const sources = recordSources(object, [card]);
  expect(sources).toEqual({
    number: { cardId: card.id, line: 'No. 2026.13.1', value: '2026.13.1' },
    object_name: { cardId: card.id, line: 'Folded paper fan', value: 'Folded paper fan' },
    date_received: { cardId: card.id, line: 'Received 20 November 2026', value: '2026-11-20' },
    description: { cardId: card.id, line: null, value: object.description },
    location_note: { cardId: card.id, line: 'Loop Box', value: 'Loop Box' },
  });
});
