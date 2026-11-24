import { expect, it } from 'vitest';
import intake from '@shared/fixtures/intake/box.json';
import { checkF2 } from '@shared/logic/aiChecks';
import { workspaceTiles } from '@shared/logic/tiles';
import { createMemoryOwnerStore } from '../../src/data/ownerStore';
import { createRepo, workspacePath } from '../../src/data/repo';
import { replay, validSyncPayload } from '../../src/data/journal';
import { createMemoryRemote } from '../../src/data/syncRemote';
import { reviewFields } from '../../src/logic/desk';
import type { CardRecord } from '@shared/logic/records';

it('takes six typed cards through checked proposals and approval', async () => {
  const store = createMemoryOwnerStore('local/exhibit-relay-desk');
  const repo = createRepo({ store });
  const workspace = await repo.createWorkspace({ name: 'Intake desk' });
  const root = workspacePath(workspace.id);
  for (const place of intake.places) await repo.putDomainRecord(`${root}/places/${place.id}`, place);
  const typed = [];
  for (const fixture of intake.cards.slice(0, 6)) {
    const card = await repo.saveCard({ transcript: fixture.transcript, side: 'typed' });
    const object = intake.objects.find((item) => item.card_ids.includes(fixture.id))!;
    await repo.putDomainRecord(`${root}/objects/${object.id}`, { ...object, card_ids: [card.id] });
    typed.push(card);
  }
  expect(workspaceTiles(await repo.registerRecords())).toMatchObject({ cards_waiting: 6, records_in_review: 6 });

  for (const [index, card] of typed.entries()) {
    const fixture = intake.cards[index]!;
    const answer = { ...fixture.fields, donor_present: fixture.donor_present };
    if (index === 0) answer.description = { value: 'An invented description', quote: answer.description.quote };
    const result = reviewFields(answer, card.transcript);
    if (index === 0) {
      expect(result.refused).toEqual(['description']);
      expect(result.fields.description).toEqual({ value: '', quote: '' });
    }
    const checked = checkF2(answer, card.transcript);
    expect(result.fields.number).toEqual(checked.number);
    await repo.approveCard(card.id, result.fields, checked.donor_present);
  }

  const records = await repo.registerRecords();
  expect(records.cards.every((card: CardRecord) => card.state === 'approved')).toBe(true);
  expect(records.history).toHaveLength(6);
  expect(workspaceTiles(records)).toEqual({
    cards_waiting: 0, records_in_review: 0, duplicates_to_check: 1, unknowns: 1,
  });
  const remote = createMemoryRemote();
  expect(await replay(store, remote, { canSync: () => true })).toMatchObject({ denied: 0 });
  for (const object of records.objects) {
    expect(await remote.read(`${root}/objects/${object.id}`)).toMatchObject({
      id: object.id, status: 'approved', unknowns: null,
    });
  }
});

it('requires unknowns to be null in the upload and strips derived lists from writes', async () => {
  const store = createMemoryOwnerStore('local/exhibit-relay-payload');
  const repo = createRepo({ store });
  const workspace = await repo.createWorkspace({ name: 'Intake desk' });
  const { unknowns: _unknowns, ...object } = intake.objects[0]!;
  const path = `${workspacePath(workspace.id)}/objects/${object.id}`;
  const remote = createMemoryRemote();
  expect(validSyncPayload(path, object)).toBe(false);
  expect(validSyncPayload(path, { ...object, unknowns: ['no_date'] })).toBe(false);
  await repo.putDomainRecord(path, { ...object, unknowns: ['no_date'] });
  await replay(store, remote, { canSync: () => true });
  expect(await remote.read(path)).toEqual({ ...object, unknowns: null });
});
