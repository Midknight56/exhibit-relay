import { afterEach, expect, it } from 'vitest';
import fixture from '@shared/fixtures/logic/round_trip_cases.json';
import { csvForRegister, importRegisterCsv, jsonForRegister, openRegisterJson } from '../../src/logic/registerActions';
import { boot, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

it('opens an export in a fresh workspace and exports byte-equal JSON', async () => {
  core = await boot('', { seedWorkspace: true });
  await core.saveConsent({ sync_on: false });
  await openRegisterJson(fixture.canonical);
  const exported = await jsonForRegister();
  expect(exported).toBe(fixture.canonical);

  await core.app.repo.deleteWorkspace();
  await core.app.repo.createWorkspace({ name: 'Fresh register' });
  await openRegisterJson(exported);
  expect(await jsonForRegister()).toBe(exported);
});

it('keeps the numbers and names when the CSV export is imported', async () => {
  core = await boot('', { seedWorkspace: true });
  await core.saveConsent({ sync_on: false });
  await importRegisterCsv('number,name\n2026.14.3,"Paper, folded"\n2026.14.4,Cube\n', { number: 0, name: 1 });
  const namesAndNumbers = async () => (await core.app.repo.registerRecords()).objects
    .map(({ number, name }) => [number, name]).sort();
  const first = await namesAndNumbers();
  expect(first).toHaveLength(2);
  const csv = await csvForRegister();
  await core.app.repo.deleteWorkspace();
  await core.app.repo.createWorkspace({ name: 'Fresh register' });
  await importRegisterCsv(csv, { number: 0, name: 1, description: 2, place: 3 });
  expect(await namesAndNumbers()).toEqual(first);
});
