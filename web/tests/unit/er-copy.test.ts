import { afterEach, expect, it } from 'vitest';
import { fieldMap } from '../../src/logic/desk';
import { photoFor, savePhoto } from '../../src/data/photos';
import { buildCopy, openOlderWorkspace, restoreFromFile } from '../../src/app/workspaces';
import { boot, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

it('opens records, links, history, local pictures and donor text in a separate store', async () => {
  core = await boot('', { seedWorkspace: true });
  const { app } = core;
  await core.saveConsent({ sync_on: false });
  const original = app.store;
  await app.repo.deleteWorkspace();
  await app.repo.createWorkspace({ name: 'Archive test' }, { pattern: 'year.item' });
  const placeId = crypto.randomUUID();
  const root = `workspaces/${app.repo.snap().workspace!.id}`;
  const at = new Date().toISOString();
  await app.repo.putDomainRecord(`${root}/places/${placeId}`, {
    id: placeId, label: 'Room', parent_id: null, created_at: at, updated_at: at, revision: 1,
  });
  const photo = new Blob([new Uint8Array(1024 * 1024)], { type: 'image/png' });
  const photoId = await savePhoto(original, photo);
  for (const index of [1, 2]) {
    const donor = `Given by Sample ${index}`;
    const card = await app.repo.saveCard({
      transcript: `2026.1\nPaper fan\n${donor}`, donor_text: donor, photo_local_id: photoId, side: 'typed',
    });
    if (index === 1) await app.repo.approveCard(card.id, fieldMap((key) => {
      const value = key === 'number' ? '2026.1' : key === 'object_name' ? 'Paper fan' : '';
      return { value, quote: value };
    }), true);
  }
  const before = await app.repo.registerRecords();
  expect(before.history).toHaveLength(1);
  const copy = await buildCopy();
  const result = await restoreFromFile(new Blob([JSON.stringify(copy)]));
  expect(result.ok).toBe(true);
  if (!result.ok) throw new Error('Copy could not be opened');
  expect(await openOlderWorkspace(result.key)).toBe(true);
  expect(app.store).not.toBe(original);
  expect(await app.repo.registerRecords()).toEqual(before);
  const restored = await photoFor(app.store, photoId);
  expect(restored?.type).toBe(photo.type);
  expect(await restored?.bytes()).toEqual(await photo.bytes());
});
