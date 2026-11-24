/// <reference types="node" />
// Google sign in names its auth domain in the popup. A real build must use the app's own Hosting address
// (<site>.web.app), not the project's firebaseapp.com one from a local .env.local; test builds keep theirs.
import { describe, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { ownAuthDomain } from '../../../auth-domain.mjs';

const FIREBASE = fileURLToPath(new URL('../../../../firebase.json', import.meta.url));
const site: string = JSON.parse(readFileSync(FIREBASE, 'utf8')).hosting.site;
const config = readFileSync(fileURLToPath(new URL('../../../vite.config.ts', import.meta.url)), 'utf8');

describe('the auth domain', () => {
  it("of a real build is the app's own Hosting address", () => {
    expect(site).toBe('exhibit-relay');
    expect(ownAuthDomain('production', FIREBASE)).toBe('exhibit-relay.web.app');
  });
  it('of a test or emulator build is left to its own env value', () => {
    expect(ownAuthDomain('e2e', FIREBASE)).toBeNull();
    expect(ownAuthDomain('development', FIREBASE)).toBeNull();
  });
  it('is set by the build config', () => {
    expect(config).toMatch(/authDomainPlugin\(r\('\.\.\/firebase\.json'\)\)/);
  });
});
