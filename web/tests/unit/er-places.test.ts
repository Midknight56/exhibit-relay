import { afterEach, expect, it } from 'vitest';
import box from '@shared/fixtures/intake/box.json';
import { addPlace, assignPlace, reparentPlace } from '../../src/logic/registerActions';
import { t } from '../../src/app/strings';
import { boot, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

it('moves an object twice and keeps one current place and both moves', async () => {
  core = await boot('', { seedWorkspace: true });
  await core.saveConsent({ sync_on: false });
  const { repo } = core.app;
  const root = repo.snap().workspace!.id;
  const object = { ...box.objects[0]!, place_id: null };
  await repo.putDomainRecord(`workspaces/${root}/objects/${object.id}`, object);
  const room = await addPlace('Room', null);
  const shelf = await addPlace('Shelf', room.id);
  expect(await assignPlace(object.id, room.id)).toMatchObject({ ok: true });
  expect(await assignPlace(object.id, shelf.id)).toMatchObject({ ok: true });
  const saved = await repo.registerRecords();
  expect(saved.objects).toHaveLength(1);
  expect(saved.objects[0]!.place_id).toBe(shelf.id);
  expect(saved.history.filter(({ action }) => action === 'move')).toEqual(expect.arrayContaining([
    expect.objectContaining({ target: object.id, old: '', new: room.id }),
    expect.objectContaining({ target: object.id, old: room.id, new: shelf.id }),
  ]));
  expect(saved.history.filter(({ action }) => action === 'move')).toHaveLength(2);
});

it('refuses a loop and leaves the tree and history alone', async () => {
  core = await boot('', { seedWorkspace: true });
  await core.saveConsent({ sync_on: false });
  const room = await addPlace('Room', null);
  const shelf = await addPlace('Shelf', room.id);
  const before = await core.app.repo.registerRecords();
  expect(await reparentPlace(room.id, shelf.id)).toEqual({ ok: false, reason: 'place_loop' });
  expect(t('reason.place_loop')).toBe('A place cannot go inside itself or a place it holds.');
  expect(await core.app.repo.registerRecords()).toEqual(before);
});
