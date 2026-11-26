import type { ComponentChildren, VNode } from 'preact';
import { expect, it, vi } from 'vitest';
import type { Job } from '@kit';
import { app } from '../../src/app/core';
import { Ledger } from '../../src/screens/S22Ledger';
import { WaitCard } from '../../src/ui/modelCard';

vi.mock('../../src/app/core', () => {
  const app = { state: {}, fb: null };
  return { app, useApp: () => app.state };
});
vi.mock('../../src/ui/theme', () => ({ matches: () => false }));

vi.mock('preact/hooks', async (original) => ({
  ...await original<typeof import('preact/hooks')>(),
  useEffect: () => {},
  useState: <T>(value: T | (() => T)) => [typeof value === 'function' ? (value as () => T)() : value, vi.fn()],
}));

function textOf(node: ComponentChildren): string {
  if (Array.isArray(node)) return node.map(textOf).join(' ');
  if (typeof node === 'string') return node;
  if (node && typeof node === 'object' && 'props' in node) {
    return textOf((node as VNode<{ children?: ComponentChildren }>).props.children);
  }
  return '';
}

it.each([
  [false, false, 'Waiting for signal'],
  [true, false, 'Still waiting for sign in.'],
  [true, true, 'Waiting for the cloud.'],
] as const)('shows the saved send reason when online is %s and signed in is %s', (online, hasUser, words) => {
  try {
    const job: Job = {
      id: 'waiting-job', kind: 'model_test', feature: 'model_test', status: 'waiting',
      attempts: 0, modelIndex: 0, quotaHits: 0, nextTryAt: null, claimedBy: null, claimUntil: null,
      deviceId: 'this-device', payload: null, payloadRef: null, bytes: 0,
      lastError: 'offline', result: null, createdAt: 0, updatedAt: 0,
    };
    // The cloud may sign in before the app opens the account's workspace.
    app.state = {
      ...app.state,
      online,
      account: 'none',
      prefs: { ...app.state.prefs, device_id: job.deviceId },
      jobs: [job],
      conflicts: [],
    };
    app.fb = { kit: { auth: { currentUser: hasUser ? { uid: 'cloud-user' } : null } } } as typeof app.fb;

    const text = textOf(Ledger());
    expect(text).toContain(words);
    if (online) expect(text).not.toContain('Waiting for signal');
  } finally {
    app.fb = null;
  }
});

it('shows sign-in words for a wait card and keeps the next-try words once signed in', () => {
  app.state = { ...app.state, online: true, account: 'none' };
  expect(textOf(WaitCard({ next: 1, saved: true }))).toBe('Still waiting for sign in.');
  app.state = { ...app.state, online: true, account: 'anonymous' };
  expect(textOf(WaitCard({ next: 1, saved: true }))).toMatch(/^Waiting for the cloud\. Saved\. Next try /);
});
