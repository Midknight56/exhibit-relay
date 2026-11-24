import { defineConfig, devices } from '@playwright/test';

// Headless only, sound muted, one worker. The test build (`--mode e2e`) keeps the fake model and fake cloud (?fake=1).
// Its own port (other apps on this PC use 4192), so two lanes can run browser tests at once. E2E_PORT changes it.
const port = Number(process.env.E2E_PORT || 4202);

export default defineConfig({
  testDir: 'tests/e2e',
  // Check free memory once for direct browser test runs too.
  globalSetup: '../tools/browser-guard.mjs',
  timeout: 60_000,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: `http://127.0.0.1:${port}`,
    headless: true,
    launchOptions: { args: ['--mute-audio'] },
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'phone', use: { ...devices['Pixel 5'], viewport: { width: 393, height: 851 } } },
    { name: 'desktop', use: { viewport: { width: 1280, height: 800 } } },
  ],
  webServer: {
    command: `npx vite build --mode e2e --outDir dist-e2e && npx vite preview --mode e2e --outDir dist-e2e --port ${port} --strictPort --host 127.0.0.1`,
    url: `http://127.0.0.1:${port}`,
    reuseExistingServer: false,
    timeout: 120_000,
  },
});
