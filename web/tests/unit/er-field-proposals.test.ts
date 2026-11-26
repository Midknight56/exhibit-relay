import { afterEach, expect, it } from 'vitest';
import intake from '@shared/fixtures/intake/box.json';
import { proposeCardFields } from '../../src/ai/features';
import { fieldMap } from '../../src/logic/desk';
import { boot, stop } from './app/boot';

const card = intake.cards[0]!;
let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

async function propose(fields = card.fields) {
  core = await boot('&device=available&offline=1', { seedWorkspace: true });
  const { app } = core;
  const saved = await app.repo.saveCard({ transcript: card.transcript, side: 'typed' });
  app.demo!.scripts.unshift({
    match: card.transcript,
    steps: [{ text: JSON.stringify({ ...fields, donor_present: false }), source: 'device' }],
  });
  return proposeCardFields(saved);
}

it('keeps the full number quote for marking on the card', async () => {
  const proposal = await propose();
  expect(proposal?.fields.number).toEqual(card.fields.number);
});

it('leaves all five unsupported fields blank and reports each refusal', async () => {
  const proposal = await propose(fieldMap(() => ({ value: 'Invented', quote: 'Missing quote' })));
  expect(proposal?.refused).toEqual(Object.keys(card.fields));
  expect(proposal?.fields).toEqual(fieldMap(() => ({ value: '', quote: '' })));
});

it('keeps the checked date value and the words it came from', async () => {
  const proposal = await propose();
  expect(proposal?.fields.date_received).toEqual(card.fields.date_received);
});
