// At 200% text the chosen value of every drop down list reads whole. A native list never wraps: at 320 px "Pick a
// country" ran under the kit's arrow. A list too narrow for its value shows the value in full under it, at the person's
// own text size (the text is not shrunk). Every screen with a list is walked, with its first and its longest choice.
import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';

type Step = { click?: string; eval?: string; waitFor?: string };
type Route = { name: string; path: string; steps?: Step[]; waitFor?: string };
const routes: Route[] = JSON.parse(readFileSync(new URL('../../../layout.routes.json', import.meta.url), 'utf8')).routes;

async function open(page: Page, name: string) {
  const route = routes.find((row) => row.name === name)!;
  await page.goto(route.path);
  await page.waitForSelector(route.waitFor ?? 'main [data-screen]');
  for (const step of route.steps ?? []) {
    if (step.click) await page.locator(step.click).first().click();
    else if (step.eval) await page.evaluate(step.eval);
    else if (step.waitFor) await page.waitForSelector(step.waitFor);
  }
}

const screens: Array<{ name: string; lists: number; open: (page: Page) => Promise<void> }> = [
  { name: 'what goes up', lists: 1, open: async (page) => { await page.goto('/?fake=1&seed=workspace#/up?ask=1'); } },
  // A second approved card, on its own object, is the one the first object can link.
  { name: 'object', lists: 1, open: async (page) => {
    await open(page, 'Object');
    await page.evaluate(async () => {
      const repo = (window as any).__shell.repo;
      const name = 'Brass ship compass in a wooden presentation box';
      const card = await repo.saveCard({ transcript: `2026.14.3\n${name}`, side: 'typed' });
      const blank = { value: '', quote: '' };
      await repo.approveCard(card.id, { number: { value: '2026.14.3', quote: '2026.14.3' },
        object_name: { value: name, quote: name }, date_received: blank, description: blank, location_note: blank }, false);
    });
  } },
  // A third object with the same number: the pair lists show only for more than two.
  { name: 'duplicates', lists: 3, open: async (page) => {
    await open(page, 'Duplicates');
    await page.evaluate(async () => {
      const repo = (window as any).__shell.repo;
      const id = crypto.randomUUID();
      const at = new Date().toISOString();
      await repo.putDomainRecord(`workspaces/${repo.snap().workspace.id}/objects/${id}`, { id, number: '2026.13.1',
        name: 'Painted paper fan with a carved handle', description: '', description_state: 'none', status: 'reviewed',
        card_ids: [], place_id: null, unknowns: null, created_at: at, updated_at: at, revision: 1 });
    });
  } },
  { name: 'locations', lists: 5, open: async (page) => {
    await open(page, 'Locations');
    await page.locator('#place-label').fill('Upper storage room, north shelving');
    await page.getByRole('button', { name: 'Add place', exact: true }).click();
    await page.locator('[data-screen="S9"] summary').click();
  } },
  { name: 'import', lists: 4, open: async (page) => {
    await page.goto('/?fake=1&seed=workspace#/import');
    await page.waitForSelector('#import-csv', { state: 'attached' });
    await page.locator('#import-csv').setInputFiles({ name: 'intake.csv', mimeType: 'text/csv',
      buffer: Buffer.from('number,name,Location note as written on the old card,place\n2026.1,Fan,,\n') });
  } },
  { name: 'history', lists: 1, open: async (page) => { await open(page, 'History'); } },
];

/** Each element's own text size doubled, as Android's largest text does to px sizes (as reach-320). */
async function largest(page: Page) {
  await page.evaluate(() => {
    const els = [...document.querySelectorAll('body *')] as HTMLElement[];
    const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
    els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * 2}px`, 'important'); });
    window.dispatchEvent(new Event('resize'));
  });
  await page.waitForTimeout(250);
}

/** Each drop down on screen whose chosen words show whole nowhere: not in its box and not under it. */
const unread = (page: Page) => page.locator('select').evaluateAll((all) => (all as HTMLSelectElement[]).flatMap((el) => {
  if (!el.getClientRects().length) return [];
  const words = el.selectedOptions[0]?.text.trim() ?? '';
  const cs = getComputedStyle(el);
  const ctx = document.createElement('canvas').getContext('2d')!;
  ctx.font = `${cs.fontWeight} ${cs.fontSize} ${cs.fontFamily}`;
  const room = el.clientWidth - parseFloat(cs.paddingLeft) - parseFloat(cs.paddingRight);
  if (ctx.measureText(words).width <= room + 1) return [];
  const under = el.closest('.select-wrap')?.querySelector('[data-select-whole]') as HTMLElement | null;
  if (under && under.textContent === words && under.getClientRects().length && under.scrollWidth <= under.clientWidth + 1
    && under.getBoundingClientRect().right <= document.documentElement.clientWidth + 1) return [];
  return [`#${el.id} "${words}": ${Math.round(ctx.measureText(words).width)} px in ${Math.round(room)}`];
}));

/** Each arrow stays inside its list's own box when the line under it shows. */
const strayArrows = (page: Page) => page.locator('.select-wrap').evaluateAll((all) => all.flatMap((wrap) => {
  const select = wrap.querySelector('select')!;
  if (!select.getClientRects().length) return [];
  const box = select.getBoundingClientRect();
  const arrow = wrap.querySelector('.icon')!.getBoundingClientRect();
  return arrow.top >= box.top - 1 && arrow.bottom <= box.bottom + 1 ? [] : [select.id];
}));

for (const width of [320, 390]) {
  for (const screen of screens) {
    test(`every list reads whole at ${width} px: ${screen.name}`, async ({ page }) => {
      await page.setViewportSize({ width, height: 700 });
      await screen.open(page);
      const lists = page.locator('select:visible');
      await expect(lists).toHaveCount(screen.lists);
      await largest(page);
      expect(await unread(page)).toEqual([]);
      expect(await strayArrows(page)).toEqual([]);
      for (let i = 0; i < screen.lists; i++) {
        const list = lists.nth(i);
        const longest = await list.evaluate((el: HTMLSelectElement) => [...el.options]
          .reduce((best, row) => (row.text.trim().length > best.text.trim().length ? row : best)).value);
        await list.selectOption(longest);
        await page.waitForTimeout(150);
        expect(await unread(page)).toEqual([]);
        expect(await strayArrows(page)).toEqual([]);
      }
      await lists.first().evaluate((el) => el.scrollIntoView({ block: 'center' }));
      await page.screenshot({ path: `test-results/select-whole/${test.info().project.name}-${width}-${screen.name.replaceAll(' ', '-')}.png` });
    });
  }
}

test('a list that fits shows its words once', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 700 });
  await page.goto('/?fake=1&seed=workspace#/up?ask=1');
  await expect(page.getByRole('combobox').first()).toBeVisible();
  await expect(page.locator('[data-select-whole]')).toHaveCount(0);
});
