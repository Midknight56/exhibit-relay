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
    // A heading never splits a word, however long: its text steps down instead.
    for (const heading of document.querySelectorAll('h1, h2, .head-title')) {
      if (!heading.getClientRects().length || getComputedStyle(heading).visibility === 'hidden') continue;
      const walk = document.createTreeWalker(heading, NodeFilter.SHOW_TEXT);
      for (let node = walk.nextNode() as Text | null; node; node = walk.nextNode() as Text | null) {
        for (const match of node.data.matchAll(/\S+/g)) {
          const range = document.createRange();
          range.setStart(node, match.index); range.setEnd(node, match.index + match[0].length);
          if (new Set([...range.getClientRects()].filter((r) => r.width > 0).map((r) => Math.round(r.top))).size > 1) out.push(`split heading "${match[0]}"`);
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

test('320 px, 200% text: What goes up with the cloud model label', async ({ page }) => {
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
  await expect(sheet.getByText('gemini-3.5-flash-lite', { exact: true })).toBeVisible();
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

// Every sheet (a panel over the screen) too: the layout list holds screens only, and the walk missed the sheets
// ("Workspac / e details" in the Workspace sheet's title).
const sheets: Array<{ name: string; path: string; open?: (page: Page) => Promise<void> }> = [
  ...['workspace', 'account', 'delete', 'copy', 'restore', 'older'].map((name) => ({ name, path: `/?fake=1&seed=workspace#/more?sheet=${name}` })),
  { name: 'sync', path: '/?fake=1&seed=workspace#/more', open: async (page) => {
    const sync = page.getByRole('switch', { name: 'Sync my data' });
    if (await sync.isChecked()) await sync.click();
    await expect(sync).not.toBeChecked();
    await sync.click();
  } },
  { name: 'model help', path: '/?fake=1&seed=workspace&device=no_api#/model', open: async (page) => {
    await page.getByRole('button', { name: 'How to turn it on', exact: true }).click();
  } },
];

for (const sheet of sheets) {
  test(`320 px, 200% text: the ${sheet.name} sheet`, async ({ page }) => {
    await page.goto(sheet.path);
    await page.waitForSelector('main [data-screen]');
    await sheet.open?.(page);
    await expect(page.getByRole('dialog')).toBeVisible();
    await page.waitForTimeout(300);
    expect(await faults(page)).toEqual([]);
  });
}

test('320 px, 200% text: the reason under Save can be scrolled into view', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace#/more?sheet=workspace');
  const dialog = page.getByRole('dialog', { name: 'Workspace details' });
  await dialog.getByLabel('Workspace name').fill('');
  await faults(page);
  const reason = dialog.getByText('Enter a workspace name.');
  await reason.scrollIntoViewIfNeeded();
  const [box, body] = [await reason.boundingBox(), await dialog.locator('.sheet-body').boundingBox()];
  expect(box!.y).toBeGreaterThanOrEqual(body!.y - 1);
  expect(box!.y + box!.height).toBeLessThanOrEqual(Math.min(640, body!.y + body!.height) + 1);
});

