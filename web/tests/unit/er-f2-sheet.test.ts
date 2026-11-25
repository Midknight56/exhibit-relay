import { expect, it, vi } from 'vitest';
import { WhatGoesUp } from '../../src/screens/S21Up';
import { t } from '../../src/app/strings';
import type { AskRequest } from '../../src/app/core';

vi.mock('preact/hooks', async (importOriginal) => ({
  ...await importOriginal<typeof import('preact/hooks')>(),
  useState: (value: unknown) => [value, vi.fn()],
}));
vi.mock('../../src/app/core', () => ({
  app: {}, closedReason: () => null, useApp: () => ({}),
}));

// Every cloud send asks every time, as on Android: no feature has standing consent, whatever the payload says.
it.each([['f2_fields', undefined, false], ['f4_description', undefined, false], ['f5_pairs', undefined, false],
  ['model_test', undefined, false], ['model_test', true, false]] as const)(
  'shows the remember option for %s (payload says %s) only when allowed', (feature, canRemember, allowed) => {
    const tree = WhatGoesUp({ req: {
      desc: { feature, kind: 'text', bytes: 1, text: 'Preview', attachments: [], canRemember },
      resolve: vi.fn(),
    } as unknown as AskRequest });
    expect(JSON.stringify(tree).includes(t('up.dont_ask'))).toBe(allowed);
  },
);
