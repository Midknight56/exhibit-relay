// On a phone the tab bar hides while a text field has focus (web/src/ui/tokens.css). A tap on a button in the bottom
// strip blurs the field first, so the tab bar comes back under the finger and takes the tap: the button never gets it.
// Every screen of layout.routes.json with a text field opens at 390 x 844 in headless Chromium. For each button that
// shows, the field is focused, the page is scrolled so the button sits in the tab bar's strip, and a real mouse tap
// goes to its centre. A click listener on the window records where the click landed and stops it, so the app does
// nothing. The button must get the click.
//
// Usage: node web/tests/e2e/tap-keyboard.mjs [--only <route name>] [--no-build]   (or npm --prefix web run tapkeyboard)
// Exit: 0 pass, 1 fail, 2 setup error, 3 not run (a game is up, or free memory under 8 GB). Headless and muted.
import { execSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { kitGateFolder } from '../../../tools/find-kit.mjs';

const root = resolve(import.meta.dirname, '..', '..', '..');
const argv = process.argv.slice(2);
const only = argv.includes('--only') ? argv[argv.indexOf('--only') + 1] : null;
const W = 390, H = 844;
const FIELD = 'textarea, input:not([type=checkbox]):not([type=radio]):not([type=range]):not([type=file]):not([type=hidden]):not([type=button]):not([type=submit])';

/** Marks each button that shows in the screen (or the open sheet) and returns their names. */
function markButtons() {
  const dialogs = [...document.querySelectorAll('[role=dialog], [role=alertdialog]')];
  const scope = dialogs.at(-1) ?? document.body;
  const out = [];
  for (const el of scope.querySelectorAll('button, [role=button]')) {
    if (el.disabled || el.closest('[inert], [aria-hidden=true], .print-only, .tabbar, .topbar')) continue;
    const cs = getComputedStyle(el);
    if (cs.display === 'none' || cs.visibility === 'hidden' || !el.getClientRects().length) continue;
    el.dataset.tapCheck = String(out.length);
    out.push((el.getAttribute('aria-label') || el.textContent || '').trim().replace(/\s+/g, ' ').slice(0, 40));
  }
  return out;
}

/** Puts button n in the tab bar's strip with the field focused; returns the tap point, or null if it cannot get there. */
function place({ n, field }) {
  const button = document.querySelector(`[data-tap-check="${n}"]`);
  const input = document.querySelectorAll(field)[0];
  if (!button || !input) return null;
  // Room under the page, so a button near the end can still be scrolled up into the strip.
  if (!document.getElementById('tap-check-room')) {
    const room = document.createElement('div');
    room.id = 'tap-check-room';
    room.style.height = `${innerHeight}px`;
    document.body.append(room);
    // And room above it, so a button near the top can be scrolled down into the strip too.
    const above = room.cloneNode();
    above.id = 'tap-check-above';
    document.body.prepend(above);
  }
  input.focus({ preventScroll: true });
  const strip = innerHeight - 40;
  button.scrollIntoView({ block: 'end' });
  window.scrollBy(0, button.getBoundingClientRect().top + button.getBoundingClientRect().height / 2 - strip);
  const r = button.getBoundingClientRect();
  const y = r.top + r.height / 2;
  if (y < innerHeight - 110 || y > innerHeight - 2) return null;
  input.focus({ preventScroll: true });
  window.__tap = null;
  return { x: r.left + r.width / 2, y };
}

async function main() {
  const gates = kitGateFolder(root);
  const { holdIfGameUp } = await import(pathToFileURL(join(gates, '_common.mjs')).href);
  const { loadChromium, runStep, startServer, stopServer, waitForMemory } =
    await import(pathToFileURL(join(gates, '_browser.mjs')).href);
  holdIfGameUp('tap_keyboard');
  if (process.exitCode) return;
  const notRun = await waitForMemory('tap_keyboard', 8, 10);
  if (notRun) { console.log(notRun); process.exitCode = 3; return; }
  const cfg = JSON.parse(readFileSync(join(root, 'layout.routes.json'), 'utf8'));
  const routes = [...cfg.routes, { name: 'Setup', path: '/?fake=1#/setup' }].filter((r) => !only || r.name === only);
  const { chromium, error } = loadChromium(join(root, 'web'));
  if (error) { console.log(`tap_keyboard: SETUP ERROR: ${error}`); process.exitCode = 2; return; }
  if (!argv.includes('--no-build')) execSync('npm --prefix web run build:e2e', { cwd: root, stdio: 'ignore', windowsHide: true });
  const server = await startServer('npx --no-install vite preview --mode e2e --outDir dist-e2e --port {port} --strictPort --host 127.0.0.1', 'http://127.0.0.1:{port}', join(root, 'web'));
  const browser = await chromium.launch({ headless: true, args: ['--mute-audio'] });
  const fails = [];
  let screens = 0, taps = 0;
  try {
    for (const route of routes) {
      const ctx = await browser.newContext({ viewport: { width: W, height: H }, deviceScaleFactor: 2 });
      const page = await ctx.newPage();
      try {
        await page.goto(server.url + route.path);
        await page.waitForSelector(route.waitFor ?? cfg.waitFor ?? 'main', { timeout: 15_000 });
        for (const step of route.steps ?? []) await runStep(page, step);
        await page.waitForTimeout(route.settleMs ?? cfg.settleMs ?? 300);
        const inSheet = (await page.$('[role=dialog], [role=alertdialog]')) ? '[role=dialog] ' : 'main ';
        const field = FIELD.split(', ').map((s) => inSheet + s).join(', ');
        const first = await page.$(field);
        if (!first || !(await first.isVisible())) continue;
        screens++;
        // Every click is caught on the window before the app sees it.
        await page.evaluate(() => window.addEventListener('click', (e) => {
          window.__tap = e.target instanceof Element ? (e.target.closest('[data-tap-check]')?.dataset.tapCheck ?? e.target.tagName) : '?';
          e.preventDefault(); e.stopImmediatePropagation();
        }, true));
        const names = await page.evaluate(markButtons);
        for (let n = 0; n < names.length; n++) {
          const at = await page.evaluate(place, { n, field });
          if (!at) continue;
          await page.waitForTimeout(50);
          await page.mouse.click(at.x, at.y);
          await page.waitForTimeout(50);
          taps++;
          const landed = await page.evaluate(() => window.__tap);
          if (landed !== String(n)) fails.push(`${route.name}: "${names[n]}" lost the tap (it went to ${landed ?? 'nothing'})`);
        }
      } catch (e) {
        fails.push(`${route.name}: could not open: ${String(e.message).split('\n')[0]}`);
      } finally {
        await ctx.close();
      }
    }
  } finally {
    await browser.close();
    stopServer(server);
  }
  if (fails.length) {
    console.log(`tap_keyboard: FAIL (${fails.length} of ${taps} taps)`);
    for (const f of fails) console.log(`  ${f}`);
    process.exitCode = 1;
  } else console.log(`tap_keyboard: PASS (${taps} taps on ${screens} screens with a text field, each button in the tab bar's strip)`);
}

main().catch((e) => { console.log(`tap_keyboard: SETUP ERROR: ${e.message}`); process.exitCode = 2; });
