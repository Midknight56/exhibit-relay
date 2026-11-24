// A donor line the person marked stays on the device: a cloud send that holds it is stopped by the send check,
// even while the card is still a draft (drafts live in the private table on web).
import { afterEach, expect, it } from 'vitest';
import { boot, openGate, stop } from './app/boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(() => stop(core));

const donor = 'Given by Sample Person';

function send(prompt: string) {
  return core.app.hybrid.router.run('model_test', { prompt }, { mode: 'ONLY_IN_CLOUD', consentGiven: true });
}

it('holds a send that carries a saved donor line', async () => {
  core = await boot('', { seedWorkspace: true });
  const { app } = core;
  await core.saveConsent({ sync_on: false });
  await app.repo.deleteWorkspace();
  await app.repo.createWorkspace({ name: 'Donor test' }, { pattern: 'year.item' });
  await openGate(core);
  await expect(send('Describe a paper fan.')).resolves.toMatchObject({ source: 'cloud' });
  await app.repo.saveCard({ transcript: `1990.4.1\nPaper fan\n${donor}`, donor_text: donor, side: 'typed' });
  await expect(send(`Describe a paper fan. ${donor}.`)).rejects.toMatchObject({ kind: 'forbidden_mode' });
  expect(app.demo!.calls).toHaveLength(1);
});
