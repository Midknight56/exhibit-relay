import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

// The bad walk in docs/JUDGES.md: no model and no signal, a typed value that is not on the card, and an old list
// with rows to fix. Each guard it leans on was switched off once and this walk failed (docs/receipts/judge-walk-guards.txt).
const main = (page: Page) => page.getByRole('main');
const press = (page: Page, name: string | RegExp) =>
  main(page).getByRole('button', typeof name === 'string' ? { name, exact: true } : { name }).first().click();
const words = (page: Page, text: string) => main(page).getByText(text, { exact: true });

test('a judge can type a card offline, is stopped on a value not on the card, and sees every row to fix', async ({ page }) => {
  await page.goto('/?fake=1&device=unavailable&offline=1');
  await expect(main(page).getByRole('heading', { name: 'From a box to a register.', exact: true })).toBeVisible();
  await page.context().setOffline(true);
  await press(page, 'Skip');
  await page.getByLabel('Workspace name', { exact: true }).fill('Harbour museum');
  await press(page, 'Start');
  await expect(page.getByRole('banner').getByText('Offline', { exact: true })).toBeVisible();

  await press(page, 'Add cards');
  await expect(words(page, 'Reading is unavailable on this device. Type the card.')).toBeVisible();
  await page.locator('[data-screen="S4"]').getByRole('button', { name: 'Type', exact: true }).click();
  await page.getByLabel('Card text', { exact: true }).fill('2026.14.3\nBrass ship compass\nShelf B2');
  await press(page, 'Save card');

  await page.getByLabel('Number', { exact: true }).fill('2026.14.3');
  await page.getByLabel('Object name', { exact: true }).fill('Silver pocket watch');
  await press(page, 'Approve card');
  await expect(words(page, 'That value does not match the words on the card.')).toBeVisible();
  await expect(main(page).getByRole('button', { name: 'Approve card', exact: true })).toBeVisible();
  await page.getByLabel('Object name', { exact: true }).fill('Brass ship compass');
  await press(page, 'Approve card');
  await expect(main(page).getByText('Approved', { exact: true })).toHaveCount(5);

  await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  await press(page, 'Register');
  await press(page, 'Import');
  const csv = 'old-register.csv';
  await page.getByLabel('Choose CSV file', { exact: true })
    .setInputFiles({ name: csv, mimeType: 'text/csv', buffer: readFileSync(resolve('public', csv)) });
  await press(page, 'Preview');
  await expect(words(page, 'Rows ready to import: 2')).toBeVisible();
  await expect(words(page, 'Rows to fix: 3')).toBeVisible();
  for (const [row, reason] of [[4, 'Add a number.'], [5, 'This number already appears in the file.'], [6, 'That place could not be found.']] as const) {
    await expect(main(page).getByRole('listitem').filter({ hasText: `Row ${row}` })).toContainText(reason);
  }
  await press(page, 'Import');
  await page.locator('header.topbar').getByRole('button', { name: 'Back', exact: true }).click(); // Back sits in header row 1 (kit frame)
  for (const number of ['2026.14.3', '2025.3.1', '2025.3.2']) await expect(main(page).getByText(number).first()).toBeVisible();
  await expect(main(page).getByText('2025.3.4')).toHaveCount(0);
});
