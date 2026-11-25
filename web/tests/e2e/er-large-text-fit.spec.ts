// Faults seen on the live site with text at 200% (25 Nov 2026): on a 390 px phone the Home counts lay on their words and
// two Import column labels ran into each other; on a 320 px phone a record number lost its last digit in its tag, and
// the cloud model names were cut off to the side on More.
import { expect, test, type Page } from '@playwright/test';
import { setup } from './er-seed';

async function bigText(page: Page) {
  await page.evaluate(() => {
    const els = [...document.querySelectorAll<HTMLElement>('body *')];
    const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
    els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * 2}px`, 'important'); });
    window.dispatchEvent(new Event('resize'));
  });
  await page.waitForTimeout(300);
}

/** Cells of a two column grid whose words run past the cell, or lie on another part of it. */
const crowded = (page: Page) => page.evaluate(() => {
  const out: string[] = [];
  for (const cell of document.querySelectorAll<HTMLElement>('main .two > *')) {
    const box = cell.getBoundingClientRect();
    const words: Array<{ text: string; rect: DOMRect; node: Node }> = [];
    const walker = document.createTreeWalker(cell, NodeFilter.SHOW_TEXT);
    for (let node = walker.nextNode() as Text | null; node; node = walker.nextNode() as Text | null) {
      if (node.parentElement!.closest('select, option')) continue;
      for (const m of node.data.matchAll(/\S+/gu)) {
        const range = document.createRange();
        range.setStart(node, m.index!); range.setEnd(node, m.index! + m[0].length);
        for (const rect of range.getClientRects()) words.push({ text: m[0], rect, node });
      }
    }
    for (const w of words) if (w.rect.right > box.right + 0.5) out.push(`"${w.text}" runs past its cell`);
    for (const a of words) for (const b of words) if (a.node !== b.node && a.text < b.text
      && a.rect.left < b.rect.right - 1 && b.rect.left < a.rect.right - 1 && a.rect.top < b.rect.bottom - 4 && b.rect.top < a.rect.bottom - 4) out.push(`"${a.text}" lies on "${b.text}"`);
  }
  return [...new Set(out)];
});

test.beforeEach(({}, info) => test.skip(info.project.name !== 'phone', 'Phone sizes are set here.'));

test('at 390 px with large text the Home counts never lie on their words', async ({ page }) => {
  await setup(page);
  await page.setViewportSize({ width: 390, height: 844 });
  await expect(page.locator('[data-screen="S3"]')).toBeVisible();
  await bigText(page);
  expect(await crowded(page)).toEqual([]);
});

test('at 390 px with large text the Import column labels stay apart', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace#/home');
  await page.setViewportSize({ width: 390, height: 844 });
  await page.getByRole('button', { name: 'Register', exact: true }).click();
  await page.getByRole('button', { name: 'Import', exact: true }).click();
  await page.getByLabel('Choose CSV file', { exact: true }).setInputFiles('public/old-register.csv');
  await expect(page.getByText('Column map', { exact: true })).toBeVisible();
  await bigText(page);
  expect(await crowded(page)).toEqual([]);
});

test('at 320 px with large text a record number shows whole in its tag', async ({ page }) => {
  await setup(page);
  await page.setViewportSize({ width: 320, height: 568 });
  await page.getByRole('button', { name: /^Duplicates to check/ }).click();
  const number = page.locator('.record-tag-num').first();
  await expect(number).toBeVisible();
  await number.evaluate((el) => { el.textContent = '2026-014-03'; });
  await bigText(page);
  const m = await number.evaluate((el) => {
    const range = document.createRange();
    range.selectNodeContents(el);
    const paper = el.closest('.record-tag-paper')!.getBoundingClientRect();
    return { textRight: range.getBoundingClientRect().right, paperRight: paper.right, screen: document.documentElement.clientWidth };
  });
  expect(m.textRight, JSON.stringify(m)).toBeLessThanOrEqual(Math.min(m.paperRight, m.screen) - 1);
});

test('at 320 px with large text the cloud model names show whole', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 568 });
  await page.goto('/?fake=1&seed=workspace#/more');
  const models = page.locator('.model-list');
  await expect(models).toBeVisible();
  await bigText(page);
  // A name's own span has no size of its own in the styles, so it follows the list, as with a phone's large text.
  await models.evaluate((el) => {
    el.querySelectorAll<HTMLElement>('.whole-word').forEach((w) => w.style.removeProperty('font-size'));
    window.dispatchEvent(new Event('resize'));
  });
  await page.waitForTimeout(200);
  const hidden = await models.evaluate((el) => {
    const range = document.createRange();
    range.selectNodeContents(el);
    const card = el.closest('.card')!.getBoundingClientRect();
    return Math.max(el.scrollWidth - el.clientWidth, Math.round(range.getBoundingClientRect().right - card.right));
  });
  expect(hidden, 'px of the model names out of sight').toBeLessThanOrEqual(1);
  // And no name is broken in two.
  expect(await models.evaluate((el) => [...el.querySelectorAll('.whole-word')]
    .filter((w) => new Set([...w.getClientRects()].map((r) => Math.round(r.top))).size > 1).map((w) => w.textContent))).toEqual([]);
  await expect(models.locator('.whole-word')).not.toHaveCount(0);
});
