import { afterEach, expect, it } from 'vitest';
import fixtures from '@shared/fixtures/messy-reads.json';
import { draftDescription, proposeCardFields } from '../../src/ai/features';
import { fieldMap } from '../../src/logic/desk';
import { boot, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

it.each(fixtures.filter(row => row.id.startsWith('fields')))('$id', async ({ input, raw, expected, leftOut }) => {
  core = await boot('&device=available&offline=1', { seedWorkspace: true });
  const { app } = core;
  const card = await app.repo.saveCard({ transcript: input, side: 'typed' });
  app.demo!.scripts.unshift({ match: '', steps: [{ text: raw, source: 'device' }] });
  const result = await proposeCardFields(card);
  if (expected === null) expect(result).toBeNull();
  else {
    expect(result).not.toBeNull();
    const values = fieldMap(name => result!.fields[name].value);
    if (typeof expected !== 'object') throw new Error('Expected card fields');
    expect(values).toMatchObject(expected);
    if (leftOut) expect(result?.refused).toEqual(leftOut);
  }
});

it.each(fixtures.filter(row => row.id.startsWith('draft')))('$id', async ({ input, raw, expected }) => {
  core = await boot('&device=available&offline=1', { seedWorkspace: true });
  const { app } = core;
  const entries = new Map(input.split('\n').map(line => {
    const colon = line.indexOf(':');
    return [line.slice(0, colon), line.slice(colon + 1).trim()];
  }));
  app.demo!.scripts.unshift({ match: '', steps: [{ text: raw, source: 'device' }] });
  const result = await draftDescription(fieldMap(name => entries.get(name) ?? ''));
  expect(result && 'draft' in result ? result.draft : null).toBe(expected);
});
