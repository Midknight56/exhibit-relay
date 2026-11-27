import { expect, test, type Page } from '@playwright/test';
import type { app } from '../../src/app/core';

const home = (page: Page) => page.locator('[data-screen="S3"]');
const review = (page: Page) => page.locator('[data-screen="S5"]');
const homeTab = (page: Page) => page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true });
type TestWindow = Window & {
  __shell: typeof app;
  approveDone: Promise<unknown>;
  pullStarted: Promise<void>;
  releasePull: () => void;
  releaseRead: () => void;
};

async function enterCard(page: Page, number: string, name: string) {
  await home(page).getByRole('button', { name: 'Add cards', exact: true }).click();
  await page.getByRole('button', { name: 'Type', exact: true }).click();
  await page.getByLabel('Card text').fill(`${number}\n${name}`);
  await page.getByRole('button', { name: 'Save card' }).click();
  await review(page).getByLabel('Number', { exact: true }).fill(number);
  await review(page).getByLabel('Object name').fill(name);
}

for (const sync of [false, true]) {
  test(`shows the pair on the first read ${sync ? 'during sync' : 'with sync off'}`, async ({ page }) => {
    await page.goto('/?fake=1#/setup');
    await page.getByLabel('Workspace name').fill('Harbour museum');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect(home(page)).toBeVisible();
    if (sync) {
      await expect.poll(() => page.evaluate(() => (window as TestWindow).__shell.state.account)).toBe('anonymous');
    } else {
      await page.getByRole('navigation').getByRole('button', { name: 'More', exact: true }).click();
      const toggle = page.getByRole('switch', { name: 'Sync my data' });
      await toggle.uncheck();
      await expect(toggle).not.toBeChecked();
      await homeTab(page).click();
    }

    await enterCard(page, '2026.14.3', 'Brass ship compass');
    if (sync) await page.evaluate(() => {
      const state = window as TestWindow;
      const { remote } = state.__shell;
      const children = remote.children!.bind(remote);
      const held = new Promise<void>((resolve) => { state.releasePull = resolve; });
      state.pullStarted = new Promise<void>((started) => {
        remote.children = async (id) => {
          const rows = await children(id);
          if (rows.some(({ path }) => path.includes('/objects/'))) {
            started();
            await held;
          }
          return rows;
        };
      });
    });
    await review(page).getByRole('button', { name: 'Approve card', exact: true }).click();
    await expect(review(page).getByRole('button', { name: 'View sources' })).toBeVisible();
    if (sync) await page.evaluate(() => (window as TestWindow).pullStarted);
    await homeTab(page).click();
    await enterCard(page, '2026-014-03', 'Compass in a wooden box');

    // Delay any extra screen read after approval. The view should already have the saved rows.
    await page.evaluate(() => {
      const state = window as TestWindow;
      const { repo } = state.__shell;
      const approve = repo.approveCard;
      const read = repo.registerRecords;
      const held = new Promise<void>((resolve) => { state.releaseRead = resolve; });
      repo.approveCard = (...args) => {
        repo.registerRecords = async () => { await held; return read(); };
        return state.approveDone = approve(...args);
      };
    });
    try {
      await review(page).getByRole('button', { name: 'Approve card', exact: true }).click();
      expect(await page.evaluate(async () => (await (window as TestWindow).approveDone) != null)).toBe(true);
      await homeTab(page).click();
      const tile = home(page).getByRole('button', { name: /^Duplicates to check/ });
      const count = await tile.locator('.chip').textContent();
      await tile.click();
      const firstList = await page.locator('[data-screen="S8"]').innerText();
      expect({ count, empty: firstList.includes('No duplicates to check.'), pair: firstList.includes('Similar numbers') &&
        firstList.includes('2026.14.3') && firstList.includes('2026-014-03') })
        .toEqual({ count: '1', empty: false, pair: true });
    } finally {
      await page.evaluate(() => {
        const state = window as TestWindow;
        state.releaseRead();
        state.releasePull?.();
      });
    }
    const matches = page.getByRole('button', { name: 'Find possible matches' });
    await expect(matches).toBeEnabled();
    await matches.click();
    await expect(page.getByRole('dialog')).toBeVisible();
    await page.getByRole('button', { name: 'Not now', exact: true }).click();
    await page.getByRole('button', { name: 'Keep both', exact: true }).click();
    await expect(page.getByText('No duplicates to check.', { exact: true })).toBeVisible();
    await homeTab(page).click();
    await expect(home(page).getByRole('button', { name: /^Duplicates to check/ }).locator('.chip')).toHaveText('0');
  });
}
