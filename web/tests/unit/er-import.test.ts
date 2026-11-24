import { afterEach, expect, it } from 'vitest';
import examples from '@shared/fixtures/logic/csv_cases.json';
import { addPlace, duplicateReview, importRegisterCsv, previewRegisterCsv } from '../../src/logic/registerActions';
import { t } from '../../src/app/strings';
import { boot, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

it('reports all three bad rows with their lines and reasons and imports the two good rows', async () => {
  core = await boot('', { seedWorkspace: true });
  await core.saveConsent({ sync_on: false });
  const { repo } = core.app;
  const ws = repo.snap().workspace!;
  const place = await addPlace('Shelf B2', null);
  await repo.putDomainRecord(`workspaces/${ws.id}/places/shelf-b2`, { ...place, id: 'shelf-b2', label: 'Shelf B2 code' });
  const { csv, columns, bad, good } = examples.mapped;
  await importRegisterCsv(`number,name\n${good[0].number},Existing record\n`, { number: 0, name: 1 });
  const preview = await previewRegisterCsv(csv, columns);
  expect(preview.bad).toEqual(bad);
  expect(preview.bad.map(({ line, reason }) => [line, t(`reason.${reason}`)])).toEqual([
    [4, 'This number already appears in the file.'],
    [5, 'Add a number.'],
    [6, 'That place could not be found.'],
  ]);
  expect(preview.good).toEqual([expect.objectContaining({ ...good[0], place_id: place.id }), good[1]]);
  expect(await importRegisterCsv(csv, columns)).toMatchObject({ bad, joined: 1 });
  const rows = await repo.registerRecords();
  expect(rows.objects).toHaveLength(3);
  expect(rows.objects).toEqual(expect.arrayContaining(preview.good.map((row) => expect.objectContaining(row))));
  expect(duplicateReview(rows.objects, []).groups).toEqual([
    { number: good[0].number, kind: 'exact', object_ids: rows.objects.filter((row) => row.number === good[0].number).map(({ id }) => id).sort() },
  ]);
});
