import { afterEach, expect, it, vi } from 'vitest';
import type { CardRecord } from '@shared/logic/records';
import drafts from '@shared/fixtures/ai/f4_drafts.json';
import { approveDescription, requestDescription } from '../../src/logic/registerActions';
import { fieldMap } from '../../src/logic/desk';
import { t } from '../../src/app/strings';
import { boot, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(async () => { await stop(core); vi.restoreAllMocks(); });

it.each(['new_date', 'new_number', 'new_name'])('refuses an F4 draft with %s and shows its reason', async (reason) => {
  core = await boot('&device=available&offline=1', { seedWorkspace: true });
  const example = drafts.cases.find((row) => row.expected.reason === reason)!;
  const { app } = core;
  const card = await app.repo.saveCard({ transcript: Object.values(example.fields).join('\n'), side: 'typed' });
  const fields: CardRecord['fields'] = approvedCardFields(example.fields);
  const object = (await app.repo.approveCard(card.id, fields, false))!;
  app.demo!.scripts.push({ match: '', steps: [{ text: JSON.stringify(example.answer) }] });
  const refused = await requestDescription(object.id);
  expect(refused).toEqual({ reason });
  expect(t(`reason.${reason}`)).not.toBe(`reason.${reason}`);
  expect((await app.repo.registerRecords()).objects[0]).toEqual(object);
});

it('marks a checked answer Draft and appends approval after the person approves it', async () => {
  core = await boot('&device=available&offline=1', { seedWorkspace: true });
  const example = drafts.cases[0]!;
  const { app } = core;
  const card = await app.repo.saveCard({ transcript: Object.values(example.fields).join('\n'), side: 'typed' });
  const object = (await app.repo.approveCard(card.id, approvedCardFields(example.fields), false))!;
  const history = (await app.repo.registerRecords()).history;
  app.demo!.scripts.push({ match: '', steps: [{ text: JSON.stringify(example.answer) }] });
  const checked = await requestDescription(object.id);
  expect(checked).toMatchObject({ ...example.answer, state: 'draft' });
  expect((await app.repo.registerRecords()).history).toEqual(history);
  if (!checked || !('draft' in checked)) throw new Error('Checked draft missing');
  await approveDescription(object.id, checked);
  const saved = await app.repo.registerRecords();
  expect(saved.objects[0]).toMatchObject({ description: example.answer.draft, description_state: 'approved' });
  expect(saved.history).toHaveLength(history.length + 1);
  expect(saved.history).toEqual(expect.arrayContaining([...history, expect.objectContaining({
    target: object.id, new: example.answer.draft,
  })]));
  expect(await approveDescription(object.id, { text: 'A later edit.', revision: saved.objects[0]!.revision }))
    .toEqual({ ok: true });
  expect(await approveDescription(object.id, checked)).toEqual({ ok: false, reason: 'err.save' });
  expect((await app.repo.registerRecords()).objects[0]?.description).toBe('A later edit.');
});

function approvedCardFields(values: (typeof drafts.cases)[number]['fields']): CardRecord['fields'] {
  return fieldMap((name) => ({
    value: name === 'date_received' ? new Date(values[name]).toISOString().slice(0, 10) : values[name],
    quote: values[name],
  }));
}

it.each(['downloadable', 'downloading', 'error'] as const)(
  'reports the %s model before drafting a description',
  async (device) => {
    core = await boot(`&device=${device === 'error' ? 'unavailable' : device}&offline=1`, { seedWorkspace: true });
    const { app } = core;
    if (device === 'error') vi.spyOn(app.hybrid.gate, 'current').mockReturnValue({ kind: 'error', message: 'download failed' });
    const run = vi.spyOn(app.hybrid.router, 'run');
    const example = drafts.cases[0]!;
    const card = await app.repo.saveCard({ transcript: Object.values(example.fields).join('\n'), side: 'typed' });
    const object = (await app.repo.approveCard(card.id, approvedCardFields(example.fields), false))!;
    expect(await requestDescription(object.id)).toEqual({ model: device });
    expect(run).not.toHaveBeenCalled();
  },
);

it('saves a typed description after a failed check and protects a newer revision', async () => {
  core = await boot('&device=unavailable&offline=1', { seedWorkspace: true });
  const { app } = core;
  vi.spyOn(app.hybrid.gate, 'current').mockReturnValue({ kind: 'error', reason: 'check_failed', message: 'check failed' });
  const example = drafts.cases[0]!;
  const card = await app.repo.saveCard({ transcript: Object.values(example.fields).join('\n'), side: 'typed' });
  const object = (await app.repo.approveCard(card.id, approvedCardFields(example.fields), false))!;
  expect(await requestDescription(object.id)).toEqual({ model: 'error' });
  const text = 'Typed from the accession register.';
  expect(await approveDescription(object.id, { text, revision: object.revision })).toEqual({ ok: true });
  expect(await approveDescription(object.id, { text: 'Old form', revision: object.revision })).toEqual({ ok: false, reason: 'err.save' });
  const saved = await app.repo.registerRecords();
  expect(saved.objects[0]).toMatchObject({ description: text, description_state: 'approved', revision: object.revision + 1 });
  expect(saved.history).toContainEqual(expect.objectContaining({ target: object.id, action: 'approve_description', new: text }));
});
