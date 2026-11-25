import { describe, expect, it, vi } from 'vitest';
import { createManualSignal, createMemoryStore } from '@kit';
import { createFakeBackend } from '../../kit/testing';
import { createHybrid } from '../../src/ai/hybrid';
import { createMemoryOwnerStore } from '../../src/data/ownerStore';

vi.mock('@shared/tables/personal_codes.json', () => ({
  default: [{ name: 'booking', pattern: '\\b[A-Z]{2}[0-9][A-Z0-9]{2,5}\\b', allow: ['AC[0-9]{3}'] }],
}));

async function openCloud(personalValues: () => string[] = () => []) {
  const backend = createFakeBackend();
  backend.answer(/./, [{ text: 'answer' }]);
  const ask = vi.fn(async () => 'send' as const);
  const owner = createMemoryOwnerStore('local/test');
  const options = {
    backend, kv: createMemoryStore(), ask, owner: () => owner, signal: createManualSignal(true), deviceId: 'test',
    source: {
      fetchAndActivate: async () => true,
      getString: (key: string) => key === 'cloud_enabled' ? 'true' : undefined,
      hasFetched: () => true,
    },
    isCloudOn: () => true, hasStandingYes: () => false, handlers: {}, personalValues,
  };
  const hybrid = createHybrid(options);
  await hybrid.config.fetch();
  return { backend, ask, run: (prompt: string, consentGiven: boolean) =>
    hybrid.router.run('model_test', { prompt }, { mode: 'ONLY_IN_CLOUD', consentGiven }) };
}

describe('shell cloud send scan', () => {
  it.each([false, true])('blocks a booking code before the cloud call (existing consent: %s)', async (consentGiven) => {
    const { run, backend, ask } = await openCloud();
    await expect.soft(run('Booking qx7k2m', consentGiven)).rejects.toMatchObject({ kind: 'forbidden_mode' });
    expect.soft(backend.calls).toHaveLength(0);
    expect(ask).not.toHaveBeenCalled();
  });

  it('sends an allowed flight number', async () => {
    const { run, backend } = await openCloud();
    await run('Flight ac123', true);
    expect(backend.calls).toHaveLength(1);
  });

  it('reads values added after the shell starts', async () => {
    const values: string[] = [];
    const { run, backend } = await openCloud(() => values);
    values.push('Dana Reyes');
    await expect.soft(run('Owner Dana-Reyes', true)).rejects.toMatchObject({ kind: 'forbidden_mode' });
    expect(backend.calls).toHaveLength(0);
  });
});

// A feature that must ask every time never has a standing yes: a queued compare job sent only on an old saved yes (the
// old sheet offered "Do not ask again" for it) now waits for a Send. A feature that may be remembered still runs.
describe('a saved yes for a feature that asks every time', () => {
  it.each([['f5_pairs', 0], ['model_test', 1]] as const)('a queued %s job with only a saved yes runs %i time(s)', async (feature, runs) => {
    const handler = vi.fn(async () => ({ done: true }));
    const owner = createMemoryOwnerStore('local/test');
    const hybrid = createHybrid({
      backend: createFakeBackend(), kv: createMemoryStore(), ask: vi.fn(async () => 'send' as const), owner: () => owner,
      signal: createManualSignal(true), deviceId: 'test', source: {
        fetchAndActivate: async () => true, getString: (key: string) => key === 'cloud_enabled' ? 'true' : undefined, hasFetched: () => true,
      },
      isCloudOn: () => true, hasStandingYes: () => true, handlers: { [feature]: handler }, personalValues: () => [],
    });
    await hybrid.config.fetch();
    await hybrid.queue.enqueue(feature, feature, { ids: [] }, { private: true, bytes: 1 });
    await hybrid.queue.tick();
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(handler).toHaveBeenCalledTimes(runs);
  });
});
