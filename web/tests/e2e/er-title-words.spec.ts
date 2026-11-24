import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { expect, test, type Page } from '@playwright/test';

// A title never breaks inside a word. Every screen of layout.routes.json opens at 320 x 568 with the text twice as big
// (Chrome on Android goes up to 200% text; the app sets its sizes in px, so each element's own size is doubled, as that
// setting does: the same step as web/tests/e2e/reach-320.mjs). For each heading, each word is measured with a Range:
// a word whose letters sit on two lines is broken inside the word. Light and dark share the layout, so one scheme.

const root = resolve(import.meta.dirname, '..', '..', '..');
const cfg = JSON.parse(readFileSync(resolve(root, 'layout.routes.json'), 'utf8')) as {
  waitFor?: string; settleMs?: number; routes: Array<{ name: string; path: string; waitFor?: string; steps?: Array<Record<string, unknown>> }>;
};
const SCREENS: Record<string, string> = { tour: 'S1', setup: 'S2', home: 'S3', more: 'S19', model: 'S20', up: 'S21', ledger: 'S22', about: 'S23', conflicts: 'Conflicts' };

async function step(page: Page, one: Record<string, unknown>) {
  if (one.click) await page.click(one.click as string);
  else if (one.fill) await page.fill((one.fill as string[])[0]!, (one.fill as string[])[1]!);
  else if (one.press) await page.keyboard.press(one.press as string);
  else if (one.waitFor) await page.waitForSelector(one.waitFor as string, { timeout: 15_000 });
  else if (one.wait) await page.waitForTimeout(one.wait as number);
  else if (one.eval) await page.evaluate(one.eval as string);
}

function bigText(scale: number) {
  const els = [...document.querySelectorAll('body *')];
  const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
  els.forEach((el, i) => { if (sizes[i]) (el as HTMLElement).style.setProperty('font-size', `${sizes[i]! * scale}px`, 'important'); });
}

/** Headings whose words sit on two lines: "<heading text>: <word>". */
function brokenWords(): string[] {
  const out: string[] = [];
  for (const heading of document.querySelectorAll('h1, h2, h3, .title, .head-title')) {
    const cs = getComputedStyle(heading);
    if (cs.display === 'none' || cs.visibility === 'hidden' || !heading.getClientRects().length) continue;
    const walker = document.createTreeWalker(heading, NodeFilter.SHOW_TEXT);
    for (let node = walker.nextNode() as Text | null; node; node = walker.nextNode() as Text | null) {
      for (const match of node.data.matchAll(/\S+/g)) {
        const range = document.createRange();
        range.setStart(node, match.index!);
        range.setEnd(node, match.index! + match[0].length);
        const lines = new Set([...range.getClientRects()].filter((r) => r.width > 0.5).map((r) => Math.round(r.top / 4)));
        if (lines.size > 1) out.push(`${(heading.textContent ?? '').trim().slice(0, 40)}: ${match[0]}`);
      }
    }
  }
  return out;
}

test.use({ viewport: { width: 320, height: 568 } });

test('no title breaks inside a word on a 320 px phone with 200% text', async ({ browser }, info) => {
  test.skip(info.project.name !== 'phone', 'one project is enough: the layout does not depend on it');
  test.setTimeout(240_000);
  const faults: string[] = [];
  const routes = [...cfg.routes, { name: 'Setup', path: '/?fake=1#/setup' }];
  for (const route of routes) {
    // A fresh context per route: saved state (a workspace, the tour) of one route must not redirect the next.
    const context = await browser.newContext({ viewport: { width: 320, height: 568 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true });
    const page = await context.newPage();
    await page.goto(route.path);
    const name = route.path.split('#/')[1]?.split('?')[0] ?? '';
    const screen = SCREENS[name];
    await page.waitForSelector(screen ? `[data-screen="${screen}"]` : route.waitFor ?? cfg.waitFor ?? 'main', { timeout: 15_000 });
    for (const one of route.steps ?? []) await step(page, one);
    await page.evaluate(() => document.fonts?.ready);
    await page.waitForTimeout(cfg.settleMs ?? 300);
    await page.evaluate(bigText, 2);
    await page.waitForTimeout(100);
    for (const word of await page.evaluate(brokenWords)) faults.push(`${route.name}: ${word}`);
    await context.close();
  }
  expect(faults).toEqual([]);
});
