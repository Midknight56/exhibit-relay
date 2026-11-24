import { afterEach, expect, it } from 'vitest';
import box from '@shared/fixtures/intake/box.json';
import expected from '@shared/fixtures/intake/expected.json';
import type { ObjectRecord } from '@shared/logic/records';
import { duplicateReview, resolveDuplicate } from '../../src/logic/registerActions';
import { boot, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
const objects = box.objects as ObjectRecord[];
afterEach(() => stop(core));

async function seed(count = 3) {
  core = await boot('', { seedWorkspace: true });
  await core.saveConsent({ sync_on: false });
  const { app } = core;
  const id = app.repo.snap().workspace!.id;
  for (const object of objects.slice(0, count)) {
    await app.repo.putDomainRecord(`workspaces/${id}/objects/${object.id}`, { ...object });
  }
  return app.repo;
}

it('shows every shared duplicate group in the 60-record intake', () => {
  expect(objects).toHaveLength(60);
  expect(duplicateReview(objects, []).groups).toEqual(expected.duplicates);
});

it.each(['keep', 'merge', 'renumber'] as const)('%s appends one history row', async (action) => {
  const repo = await seed();
  const [left, right] = objects;
  const history = (await repo.registerRecords()).history;
  const result = await resolveDuplicate(left.id, right.id, action, expected.journey.fixed_number);
  expect(result).toMatchObject({ ok: true });
  const saved = await repo.registerRecords();
  expect(saved.history).toHaveLength(history.length + 1);
  expect(saved.history).toEqual(expect.arrayContaining([...history, expect.objectContaining({ action })]));
  if (action === 'merge') {
    expect(saved.objects).toHaveLength(2);
    expect(saved.objects.find(({ id }) => id === left.id)?.card_ids).toEqual([...left.card_ids, ...right.card_ids]);
    expect(saved.objects.some(({ id }) => id === right.id)).toBe(false);
  } else {
    expect(saved.objects).toHaveLength(3);
    if (action === 'renumber') expect(saved.objects.find(({ id }) => id === right.id)?.number).toBe(expected.journey.fixed_number);
  }
});

it('refuses a number already used after normalizing it', async () => {
  const repo = await seed();
  const before = await repo.registerRecords();
  const [left, right] = objects;
  expect(await resolveDuplicate(left.id, right.id, 'renumber', left.number.replaceAll('.', '-'))).toMatchObject({ ok: false });
  expect(await repo.registerRecords()).toEqual(before);
});

it('shows a checked F5 pair as a candidate without changing records', async () => {
  const repo = await seed();
  const before = await repo.registerRecords();
  const [left, , third] = objects;
  const candidate = { a: left.id, b: third.id, quote_a: left.name, quote_b: third.name, why: 'Related', kind: 'candidate' as const };
  expect(duplicateReview(before.objects, [candidate]).candidates).toContainEqual(candidate);
  expect(await repo.registerRecords()).toEqual(before);
});
