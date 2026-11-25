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

// Field finding, the description draft and the batch compare ask every time (as on Android); the model check may be
// remembered, unless the payload itself says no.
it.each([['f2_fields', undefined, false], ['f4_description', undefined, false], ['f5_pairs', undefined, false],
  ['model_test', undefined, true], ['model_test', false, false]] as const)(
  'shows the remember option for %s (payload says %s) only when allowed', (feature, canRemember, allowed) => {
    const tree = WhatGoesUp({ req: {
      desc: { feature, kind: 'text', bytes: 1, text: 'Preview', attachments: [], canRemember },
      resolve: vi.fn(),
    } as unknown as AskRequest });
    expect(JSON.stringify(tree).includes(t('up.dont_ask'))).toBe(allowed);
  },
);
