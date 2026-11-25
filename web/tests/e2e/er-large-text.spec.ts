import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';

// Every screen of layout.routes.json, and What goes up, at 320 px with all text at 200%: no word split across two lines,
// no text cut or off the screen, no sideways scroll. A word of 14 or more characters (a model name) may wrap, never cut.
test.use({ viewport: { width: 320, height: 640 } });

type Step = { click?: string; eval?: string; waitFor?: string };
type Route = { name: string; path: string; steps?: Step[]; waitFor?: string };
const cfg: { routes: Route[]; waitFor: string } = JSON.parse(readFileSync(new URL('../../../layout.routes.json', import.meta.url), 'utf8'));

async function faults(page: Page) {
  await page.evaluate(() => {
    const els = [...document.querySelectorAll<HTMLElement>('body *')];
    const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
    els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * 2}px`, 'important'); });
  });
  await page.evaluate(() => document.fonts?.ready);
  await page.waitForTimeout(200);
  return page.evaluate(() => {
    const out: string[] = [];
    const width = document.documentElement.clientWidth;
    if (document.documentElement.scrollWidth > width + 1) out.push(`the page scrolls sideways: ${document.documentElement.scrollWidth} px`);
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    for (let node = walker.nextNode() as Text | null; node; node = walker.nextNode() as Text | null) {
      const el = node.parentElement!;
      if (!node.data.trim() || el.closest('pre, textarea, option, select, script, style, [hidden]')) continue;
      const style = getComputedStyle(el);
      if (style.visibility === 'hidden' || !el.getClientRects().length || el.getBoundingClientRect().width <= 1) continue;
      for (const match of node.data.matchAll(/\S+/g)) {
        const range = document.createRange();
        range.setStart(node, match.index); range.setEnd(node, match.index + match[0].length);
        const rects = [...range.getClientRects()].filter((r) => r.width > 0);
        if (!rects.length) continue;
        if (match[0].length < 14 && new Set(rects.map((r) => Math.round(r.top))).size > 1) out.push(`split word "${match[0]}"`);
        // Cut: past the screen, or past an ancestor that hides what overflows it (a sideways scroller is allowed).
        for (let box: HTMLElement | null = el; box; box = box.parentElement) {
          const s = getComputedStyle(box);
          if (s.overflowX === 'auto' || s.overflowX === 'scroll') break;
          const clips = s.overflowX === 'hidden' || s.overflowX === 'clip';
          const edge = box === document.body || box === document.documentElement ? { left: 0, right: width } : clips ? box.getBoundingClientRect() : null;
          if (edge && rects.some((r) => r.right > edge.right + 1 || r.left < edge.left - 1)) { out.push(`cut text "${match[0]}"`); break; }
        }
      }
    }
    return [...new Set(out)];
  });
}

for (const route of cfg.routes) {
  test(`320 px, 200% text: ${route.name}`, async ({ page }) => {
    await page.goto(route.path);
    await page.waitForSelector(route.waitFor ?? cfg.waitFor);
    for (const step of route.steps ?? []) {
      if (step.click) await page.locator(step.click).first().click();
      else if (step.eval) await page.evaluate(step.eval);
      else if (step.waitFor) await page.waitForSelector(step.waitFor);
    }
    await page.waitForTimeout(300);
    expect(await faults(page)).toEqual([]);
  });
}

test('320 px, 200% text: What goes up with the model name', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&device=unavailable#/review');
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(async () => {
    const card = await (window as any).__shell.repo.saveCard({ transcript: '2026.14.3\nBrass ship compass', side: 'typed' });
    location.hash = '#/review/' + card.id;
  });
  await page.getByRole('button', { name: 'Find fields in card text', exact: true }).click();
  const sheet = page.getByRole('dialog', { name: 'What goes up' });
  const send = sheet.getByRole('button', { name: 'Send', exact: true });
  const on = sheet.getByRole('button', { name: 'Cloud help', exact: true });
  const country = sheet.getByLabel('Where do you live?');
  await expect(on.or(send).or(country).first()).toBeVisible();
  if (await on.count()) await on.click();
  await expect(send.or(country).first()).toBeVisible();
  if (await country.count()) {
    await sheet.getByRole('button', { name: 'Yes', exact: true }).click();
    await country.selectOption('US');
    await sheet.getByRole('button', { name: 'Continue', exact: true }).click();
  }
  await expect(send).toBeVisible();
  await expect(sheet.getByText(/gemini/).first()).toBeVisible();
  expect(await faults(page)).toEqual([]);
  // The text to be sent shows whole: none of it sits to the side, behind a scroll.
  const hidden = await sheet.locator('[data-payload]').evaluate((el) => el.scrollWidth - el.clientWidth);
  expect(hidden, 'payload px hidden to the side').toBeLessThanOrEqual(1);
});

// Control: the check itself finds a split word, a cut word and a sideways page when they are there.
test('the check finds a planted split word and a planted cut word', async ({ page }) => {
  await page.goto('/?fake=1#/about');
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(() => {
    const host = document.querySelector('main [data-screen]')!;
    host.insertAdjacentHTML('afterbegin', '<p style="width:40px;overflow-wrap:anywhere">Locations</p>'
      + '<p style="width:40px;overflow:hidden;white-space:nowrap">Historical</p>');
  });
  const found = await faults(page);
  expect(found).toContain('split word "Locations"');
  expect(found).toContain('cut text "Historical"');
});
