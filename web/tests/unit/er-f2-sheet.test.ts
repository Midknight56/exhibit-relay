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

it.each([['f2_fields', false], ['f4_description', true]] as const)(
  'shows the remember option for %s only when allowed', (feature, allowed) => {
    const tree = WhatGoesUp({ req: {
      desc: { feature, kind: 'text', bytes: 1, text: 'Preview', attachments: [] },
      resolve: vi.fn(),
    } as unknown as AskRequest });
    expect(JSON.stringify(tree).includes(t('up.dont_ask'))).toBe(allowed);
  },
);
