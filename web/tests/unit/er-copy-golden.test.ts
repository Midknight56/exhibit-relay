/// <reference types="node" />
// shared/fixtures/copy/golden_copy.json is the one copy format: web and Android open it and save it byte for byte.
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { afterEach, expect, it, vi } from 'vitest';
import { photoFor } from '../../src/data/photos';
import { buildCopy, copyText, openOlderWorkspace, restoreFromFile } from '../../src/app/workspaces';
import { boot, stop } from './app/boot';

const golden = readFileSync(fileURLToPath(new URL('../../../shared/fixtures/copy/golden_copy.json', import.meta.url)), 'utf8');
const P1 = '7a8b9cad-becf-4a7b-8c8d-9e0f1a2b3c4d';
const P2 = '8b9cadbe-cfd0-4b8c-9d9e-0f1a2b3c4d5e';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(async () => {
  vi.useRealTimers();
  await stop(core);
});

async function openGolden() {
  core = await boot('');
  const result = await restoreFromFile(new Blob([golden]));
  expect(result.ok).toBe(true);
  if (!result.ok) throw new Error('Golden copy could not be opened');
  expect(await openOlderWorkspace(result.key)).toBe(true);
  return core.app;
}

it('opens the golden copy with drafts and pictures', async () => {
  const app = await openGolden();
  expect(app.repo.snap().workspace?.name).toBe('Harbour museum');
  const records = await app.repo.registerRecords();
  expect(records.cards.map((card) => card.state).sort()).toEqual(['approved', 'new']);
  expect(records.cards.find((card) => card.state === 'new')?.donor_text).toBe('Given by Sample Person');
  expect(records.objects).toHaveLength(1);
  expect(records.places).toHaveLength(1);
  expect(records.history).toHaveLength(2);
  const pictures = JSON.parse(golden).register.pictures as { key: string; value: { type: string; base64: string } }[];
  for (const id of [P1, P2]) {
    const saved = pictures.find((entry) => entry.key === `picture:${id}`)!.value;
    const restored = await photoFor(app.store, id);
    expect(restored?.type).toBe(saved.type);
    expect(Buffer.from(await restored!.arrayBuffer()).toString('base64')).toBe(saved.base64);
  }
});

it('saves the golden copy byte for byte', async () => {
  await openGolden();
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-11-22T10:15:00.000Z'));
  expect(copyText(await buildCopy())).toBe(golden);
});
