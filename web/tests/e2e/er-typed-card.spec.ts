import { expect, test, type Page } from '@playwright/test';

// With no model, a person types the fields from the card and approves them. A typed value that is not on the card
// is refused before anything is saved, the same as on Android.
const main = (page: Page) => page.getByRole('main');
const press = (page: Page, name: string) => main(page).getByRole('button', { name, exact: true }).first().click();

async function start(page: Page, text: string) {
  await page.goto('/?fake=1&device=unavailable#/setup');
  await page.getByLabel('Workspace name', { exact: true }).fill('Harbour museum');
  await press(page, 'Start');
  await press(page, 'Add cards');
  await page.locator('[data-screen="S4"]').getByRole('button', { name: 'Type', exact: true }).click();
  await page.getByLabel('Card text', { exact: true }).fill(text);
  await press(page, 'Save card');
}

test('a card typed by hand is approved with the words on the card', async ({ page }) => {
  await start(page, '2026.14.3\nBrass ship compass\nShelf B2');
  await page.getByLabel('Number', { exact: true }).fill('2026.14.3');
  await page.getByLabel('Object name', { exact: true }).fill('Brass ship compass');
  await press(page, 'Approve card');
  await expect(main(page).getByText('Approved', { exact: true })).toHaveCount(5);
  await press(page, 'View sources');
  await expect(main(page).getByText('2026.14.3').first()).toBeVisible();
  await expect(main(page).getByText('Brass ship compass').first()).toBeVisible();
});

test('a typed value that is not on the card is refused and nothing is saved', async ({ page }) => {
  await start(page, '2026.14.3\nBrass ship compass\nShelf B2');
  await page.getByLabel('Number', { exact: true }).fill('2026.14.3');
  await page.getByLabel('Object name', { exact: true }).fill('Silver pocket watch');
  await press(page, 'Approve card');
  await expect(main(page).getByText('That value does not match the words on the card.', { exact: true })).toBeVisible();
  await expect(main(page).getByRole('button', { name: 'Approve card', exact: true })).toBeVisible();
  await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  await expect(main(page).getByRole('button', { name: /^Cards waiting/ })).toContainText('1');
});
