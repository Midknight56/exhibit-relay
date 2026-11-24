// Google sign in names its auth domain in the popup. A real (production) build uses the app's own Hosting address,
// <site>.web.app from firebase.json, where Firebase Hosting serves /__/auth/handler itself. So the popup names Exhibit
// Relay's own address, and a stale local .env value cannot ship. Test and emulator builds keep their own value.
import { readFileSync } from 'node:fs';

/** The auth domain a build of this mode must use, or null to keep the env value. */
export function ownAuthDomain(mode, firebaseJsonPath) {
  if (mode !== 'production') return null;
  const site = JSON.parse(readFileSync(firebaseJsonPath, 'utf8')).hosting?.site;
  if (!site) throw new Error('firebase.json has no hosting.site: a real build needs it for the sign in address');
  return `${site}.web.app`;
}

/** The Vite plugin: sets VITE_FIREBASE_AUTH_DOMAIN for a production build. */
export function authDomainPlugin(firebaseJsonPath) {
  return {
    name: 'own-auth-domain',
    config(_, { mode }) {
      const domain = ownAuthDomain(mode, firebaseJsonPath);
      if (domain) return { define: { 'import.meta.env.VITE_FIREBASE_AUTH_DOMAIN': JSON.stringify(domain) } };
    },
  };
}
