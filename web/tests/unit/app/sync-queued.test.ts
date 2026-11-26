// A change saved while a sync is running must still be sent when that sync then fails.
import { afterEach, expect, it, vi } from 'vitest';
import { withWorkspaceFields } from '../../../../shared/fixtures/workspace-fields';
import { boot, openGate, stop, until } from './boot';

let core: Awaited<ReturnType<typeof boot>>;
afterEach(async () => {
  await stop(core);
  vi.restoreAllMocks();
});

it('sends a change saved during a sync that then fails', async () => {
  core = await boot();
  const { app } = core;
  app.hybrid.queue.stop();
  await openGate(core);
  await core.saveConsent({ sync_on: true });
  void core.kickSync();
  await until(() => core.canSync());
  await app.repo.createWorkspace(withWorkspaceFields({ name: 'My job' }));
  const waiting = async () => (await app.store.all('changes')).length;
  await vi.waitFor(async () => {
    await core.kickSync();
    expect(await waiting()).toBe(0);
  });
  let reads = 0;
  vi.spyOn(app.remote, 'children').mockImplementation(async () => {
    if (reads++ === 0) {
      await app.repo.updateWorkspace({ ...app.repo.snap().workspace!, name: 'Saved during the sync' });
      throw new Error('server unavailable');
    }
    return [];
  });
  await core.kickSync();
  await until(() => reads > 0);
  await new Promise((done) => setTimeout(done, 100));
  expect(await app.store.all('changes')).toEqual([]);
});
