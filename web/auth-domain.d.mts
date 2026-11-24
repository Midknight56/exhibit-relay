import type { Plugin } from 'vite';
/** The auth domain a build of this mode must use, or null to keep the env value. */
export function ownAuthDomain(mode: string, firebaseJsonPath: string): string | null;
/** The Vite plugin: sets VITE_FIREBASE_AUTH_DOMAIN for a production build. */
export function authDomainPlugin(firebaseJsonPath: string): Plugin;
