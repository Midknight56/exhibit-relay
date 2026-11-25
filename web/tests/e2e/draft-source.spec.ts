// The judge steps say a drafted description shows which side answered ("On this device" / "In the cloud"), as every other
// model answer does. It showed only "Draft".
import { expect, test, type Page } from '@playwright/test';

const words = 'Folded paper fan kept with the register.';

/** One approved object with the fake model's next answer, and the draft asked for. */
async function askDraft(page: Page, query: string) {
  await page.goto(`/?fake=1&seed=workspace&device=available${query}#/object`);
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(async () => {
    const repo = (window as any).__shell.repo;
    const card = await repo.saveCard({ transcript: '2026.13.1\nFolded paper fan', side: 'typed' });
    const blank = { value: '', quote: '' };
    const object = await repo.approveCard(card.id, { number: { value: '2026.13.1', quote: '2026.13.1' },
      object_name: { value: 'Folded paper fan', quote: 'Folded paper fan' }, date_received: blank, description: blank,
      location_note: blank }, false);
    location.hash = '#/object/' + object.id;
  });
  const object = page.locator('[data-screen="S6"] article');
  await expect(object.getByRole('button', { name: 'Draft description', exact: true })).toBeVisible();
  await page.evaluate((text) => {
    (window as any).__shell.demo.scripts.push({ match: '', steps: [{ text: JSON.stringify({ draft: text }) }] });
  }, words);
  await object.getByRole('button', { name: 'Draft description', exact: true }).click();
  return object;
}

/** The first cloud send asks age and country, then shows the payload. */
async function send(page: Page) {
  const sheet = page.getByRole('dialog', { name: 'What goes up' });
  await expect(sheet).toBeVisible();
  const on = sheet.getByRole('button', { name: 'Cloud help', exact: true });
  const go = sheet.getByRole('button', { name: 'Send', exact: true });
  const country = sheet.getByLabel('Where do you live?');
  await expect(on.or(go).or(country).first()).toBeVisible();
  if (await on.count()) await on.click();
  await expect(go.or(country).first()).toBeVisible();
  if (await country.count()) {
    await sheet.getByRole('button', { name: 'Yes', exact: true }).click();
    await country.selectOption('US');
    await sheet.getByRole('button', { name: 'Continue', exact: true }).click();
  }
  await go.click();
}

test('a draft written on the device says so', async ({ page }) => {
  const object = await askDraft(page, '&offline=1');
  const draft = object.locator('.card', { hasText: words });
  await expect(draft).toBeVisible();
  await expect(draft.locator('[data-chip="device"]')).toHaveText('On this device');
  await expect(draft.locator('[data-chip="cloud"]')).toHaveCount(0);
  // The saved record carries no label: it is the person's record once approved.
  await draft.getByRole('button', { name: 'Approve', exact: true }).click();
  await expect(object.locator('.card')).toHaveCount(0);
  await expect(object.locator('[data-chip]')).toHaveCount(0);
});

test('a draft written in the cloud says so', async ({ page }) => {
  const object = await askDraft(page, '');
  await send(page);
  const draft = object.locator('.card', { hasText: words });
  await expect(draft).toBeVisible();
  await expect(draft.locator('[data-chip="cloud"]')).toHaveText('In the cloud');
  await expect(draft.locator('[data-chip="device"]')).toHaveCount(0);
});

for (const scheme of ['light', 'dark'] as const) {
  test(`the draft's label fits at 320 px with text at 200%, ${scheme}`, async ({ page }, info) => {
    test.skip(info.project.name !== 'phone', 'Phone sizes are set here.');
    await page.emulateMedia({ colorScheme: scheme });
    await page.setViewportSize({ width: 320, height: 700 });
    const object = await askDraft(page, '&offline=1');
    const draft = object.locator('.card', { hasText: words });
    await expect(draft).toBeVisible();
    await page.evaluate(async () => {
      await document.fonts.ready;
      const els = [...document.querySelectorAll<HTMLElement>('body *')];
      const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
      els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * 2}px`, 'important'); });
      window.dispatchEvent(new Event('resize'));
    });
    await page.waitForTimeout(250);
    const fits = await draft.evaluate((card) => {
      const box = card.getBoundingClientRect();
      return [...card.querySelectorAll('.chip')].map((chip) => {
        const r = chip.getBoundingClientRect();
        return { words: chip.textContent, inside: r.left >= box.left - 1 && r.right <= box.right + 1 };
      });
    });
    expect(fits).toEqual([{ words: 'Draft', inside: true }, { words: 'On this device', inside: true }]);
    await draft.evaluate((el) => el.scrollIntoView({ block: 'center' }));
    await page.screenshot({ path: `test-results/draft-source/web-320-${scheme}.png` });
  });
}
