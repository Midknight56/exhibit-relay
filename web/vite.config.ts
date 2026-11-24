import { defineConfig } from 'vite';
import preact from '@preact/preset-vite';
import { fileURLToPath } from 'node:url';
import { readFileSync } from 'node:fs';
import { privacyPlugin } from './privacy-page.mjs';
import { swPlugin } from './kit/swBuild.mjs';
import { requireKeys } from './kit/requireKeys.mjs';
import { authDomainPlugin } from './auth-domain.mjs';
import { themePlugin } from '../tools/theme.mjs';

const r = (p: string) => fileURLToPath(new URL(p, import.meta.url));

// A production build (the one deployed for judges) stops when a Firebase key is missing; tools/gates/prod_guard.mjs
// proves it, and that the demo model stays out of it (release_gate runs it).
const REQUIRED_KEYS = ['VITE_FIREBASE_API_KEY', 'VITE_FIREBASE_APP_ID', 'VITE_FIREBASE_AUTH_DOMAIN', 'VITE_FIREBASE_PROJECT_ID', 'VITE_RECAPTCHA_ENTERPRISE_SITE_KEY'];

// Exhibit Relay's own colour roles (the 24 Nov 2026 redesign: the tag, row dividers, duplicate and approved). The kit
// theme tool writes only the shared roles, so this writes these from the same theme.json, light and dark. A role the
// file does not have is left out, and er.css falls back to a shared role.
const ER_ROLES = ['hair', 'tag_paper', 'tag_ink', 'tag_device', 'duplicate', 'approved'];
function erColours() {
  const id = 'virtual:er-colours.css';
  const file = r('../shared/tables/theme.json');
  const block = (set: Record<string, string> | undefined) => ER_ROLES.filter((role) => /^#[\da-f]{6}$/i.test(set?.[role] ?? ''))
    .map((role) => `--${role.replace('_', '-')}: ${set![role]};`).join(' ');
  return {
    name: 'er-colours',
    resolveId: (source: string) => (source === id ? `\0${id}` : undefined),
    load(source: string) {
      if (source !== `\0${id}`) return;
      this.addWatchFile(file);
      let palette: { light?: Record<string, string>; dark?: Record<string, string> } = {};
      try {
        const theme = JSON.parse(readFileSync(file, 'utf8'));
        palette = theme.palettes?.[theme.default] ?? {};
      } catch { /* no app theme: the shell theme alone, and er.css falls back */ }
      const light = block(palette.light);
      const dark = block(palette.dark);
      return `${light ? `:root { ${light} }` : ''}${dark ? `\n@media (prefers-color-scheme: dark) { :root { ${dark} } }` : ''}\n`;
    },
  };
}

export default defineConfig({
  plugins: [authDomainPlugin(r('../firebase.json')), requireKeys({ keys: REQUIRED_KEYS, envDir: r('..') }), preact(), themePlugin(), erColours(), privacyPlugin({ policyPath: r('../PRIVACY.md'), appName: JSON.parse(readFileSync(r('../shared/tables/app.json'), 'utf8')).app_name }), swPlugin({ name: 'exhibit-relay' })],
  envDir: r('..'),
  resolve: { alias: {
    '@kit': r('./kit/index.ts'), '@shared': r('../shared'),
    ajv: r('./node_modules/ajv'), 'ajv-formats': r('./node_modules/ajv-formats'),
  } },
  server: { port: 5173, strictPort: true, fs: { allow: [r('..')] } },
  build: { target: 'es2022', sourcemap: false },
  test: { include: ['tests/unit/**/*.test.ts'], environment: 'node',
    // The app tests boot the whole app in Node; 5 s was too short on a busy machine.
    testTimeout: 20000 },
});
