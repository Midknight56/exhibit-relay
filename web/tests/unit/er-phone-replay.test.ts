import { afterEach, expect, it } from 'vitest';
import bank from '@shared/fixtures/phone-replay-bank.json';
import { draftDescription, proposeCardFields, readCardPicture } from '../../src/ai/features';
import { cardPhotoAfter, cardPhotoDigitWords } from '../../src/logic/cardPhotoCheck';
import { boot, stop } from './app/boot';

const pixel = Uint8Array.from(
  atob('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGP4DwABAQEAsTj2FAAAAABJRU5ErkJggg=='),
  char => char.charCodeAt(0),
);

let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

it.each(bank)('$id', async (entry) => {
  core = await boot('&device=available&offline=1', { seedWorkspace: true });
  const { app } = core;
  const model = app.demo!;
  const script = { match: '', steps: entry.raw.map(text => ({ text, source: 'device' as const })) };
  model.scripts.unshift(script);
  const start = model.calls.length;
  const shown = await replay(entry);
  expect(script.steps).toHaveLength(0);
  const calls = model.calls.slice(start);
  // The web can retry a refused read after the phone recording has ended.
  const retriesAfterRefusal = entry.read === 'f2_fields' && entry.shown === null && entry.raw.length === 1;
  expect(calls).toHaveLength(retriesAfterRefusal ? 2 : entry.raw.length);
  expect(calls.every(call => call.source === 'device')).toBe(true);
  expect(shown).toStrictEqual(entry.shown);
});

async function replay(entry: typeof bank[number]) {
  switch (entry.read) {
    case 'f1_card_text': {
      // The stand-in returns the recorded answer regardless of the photo.
      const answer = await readCardPicture(new Blob([pixel], { type: 'image/png' }));
      return answer ? {
        text: answer.text,
        noteWords: cardPhotoDigitWords(cardPhotoAfter(null, 'photo', answer.text)),
      } : null;
    }
    case 'f2_fields': {
      if (entry.input === undefined) throw new Error('Missing card text');
      const card = await core.app.repo.saveCard({
        transcript: entry.input, side: 'typed', donor_text: entry.donorText,
      });
      const answer = await proposeCardFields(card);
      return answer ? { fields: answer.fields, refused: answer.refused } : null;
    }
    case 'f4_description': {
      if (!entry.approved) throw new Error('Missing approved fields');
      const answer = await draftDescription(entry.approved);
      return answer && 'draft' in answer ? { draft: answer.draft } : null;
    }
    default:
      throw new Error(`Unknown read: ${entry.read}`);
  }
}
