import { afterEach, expect, it } from 'vitest';
import intake from '@shared/fixtures/intake/box.json';
import { boot, openGate, stop, until } from './app/boot';
import { replay } from '../../src/data/journal';
import { workspacePath } from '../../src/data/repo';
import { createMemoryRemote } from '../../src/data/syncRemote';
import { proposeCardFields, readCardPicture } from '../../src/ai/features';

let core: Awaited<ReturnType<typeof boot>> | undefined;
afterEach(async () => { if (core) await stop(core); });

it('redacts marked donor lines after spacing edits and waits for consent before sending F2', async () => {
  core = await boot('', { seedWorkspace: true });
  await core.saveConsent({ sync_on: false });
  await openGate(core);
  const { app } = core;
  expect(app.hybrid.config.cloudEnabled()).toBe(true);
  expect(core.cloudOpen()).toBe(true);
  const fixture = intake.cards[0]!;
  const donor = 'Given by A. Sample';
  const draft = await app.repo.saveCard({
    transcript: `${fixture.transcript}\nGiven  by A.   Sample`, side: 'typed',
  });
  const card = (await app.repo.setCardDonorLines(draft.id, donor))!;
  app.demo!.scripts.push({
    match: fixture.fields.number.quote,
    steps: [{ text: JSON.stringify({ ...fixture.fields, donor_present: false }) }],
  });
  const pending = proposeCardFields(card);
  await Promise.race([pending, until(() => !!app.state.ask)]);
  expect(app.state.ask).not.toBeNull();
  expect(app.demo!.calls).toEqual([]);
  expect(app.state.ask!.desc.text).not.toMatch(/Sample|Given\s+by/);
  app.state.ask!.resolve('not_now');
  await pending;
  expect(app.demo!.calls).toEqual([]);

  const sent = proposeCardFields(card);
  await until(() => !!app.state.ask);
  app.state.ask!.resolve('send');
  const proposal = await sent;
  expect(proposal?.fields.number).toEqual(fixture.fields.number);
  expect(app.demo!.calls).toEqual([{ prompt: expect.stringContaining(fixture.fields.number.quote), source: 'cloud' }]);
  expect(app.demo!.calls[0]!.prompt).not.toMatch(/Sample|Given\s+by/);
  await app.repo.approveCard(card.id, proposal!.fields, true);
  const remote = createMemoryRemote();
  await replay(app.store, remote, { canSync: () => true });
  const saved = await remote.read(`${workspacePath(app.repo.snap().workspace!.id)}/cards/${card.id}`);
  expect(saved).toMatchObject({ donor_present: true });
  expect(JSON.stringify(saved)).not.toMatch(/Sample|donor_text|photo_local_id|image|picture/);
});

it('never sends a card picture to the cloud, even after an empty device answer', async () => {
  core = await boot('&device=available');
  await openGate(core);
  const { app } = core;
  app.demo!.scripts.push({ match: '', steps: [{ text: '{"text":""}' }] });
  const photo = new Blob(['fake picture'], { type: 'image/png' });
  expect(await readCardPicture(photo)).toBeNull();
  expect(app.state.ask).toBeNull();
  expect(app.demo!.calls.map((call) => call.source)).toEqual(['device']);
});

it('asks for exact card characters and preserves them in the returned text', async () => {
  core = await boot('&device=available');
  await openGate(core);
  const text = 'No. O7\nL0T l-2O\nRecieved';
  core.app.demo!.scripts.push({ match: '', steps: [{ text: JSON.stringify({ text }), source: 'device' }] });
  const photo = new Blob(['fake picture'], { type: 'image/png' });

  expect(await readCardPicture(photo)).toMatchObject({ text });
  expect(core.app.demo!.calls[0]?.prompt).toContain('keep O and 0 distinct');
});
