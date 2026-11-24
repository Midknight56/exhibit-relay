import { expect, test, type Page } from '@playwright/test';

// Give new number names the record that changes, and the person can pick either record of a pair.
const main = (page: Page) => page.getByRole('main');
const press = (page: Page, name: string | RegExp) =>
  main(page).getByRole('button', typeof name === 'string' ? { name, exact: true } : { name }).first().click();

async function typeRecord(page: Page, number: string, name: string) {
  await press(page, 'Add cards');
  await page.locator('[data-screen="S4"]').getByRole('button', { name: 'Type', exact: true }).click();
  await page.getByLabel('Card text', { exact: true }).fill(`${number}\n${name}`);
  await press(page, 'Save card');
  await page.getByLabel('Number', { exact: true }).fill(number);
  await page.getByLabel('Object name', { exact: true }).fill(name);
  await press(page, 'Approve card');
  await expect(main(page).getByRole('button', { name: 'View sources' })).toBeVisible();
  // On a phone the tabs hide while the keyboard is open: close it first, as a person would.
  await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
}

for (const [pick, other] of [['Brass ship compass', 'Compass in a wooden box'], ['Compass in a wooden box', 'Brass ship compass']]) {
  test(`Give new number changes the record picked: ${pick}`, async ({ page }) => {
    await page.goto('/?fake=1&device=unavailable#/setup');
    await page.getByLabel('Workspace name', { exact: true }).fill('Harbour museum');
    await press(page, 'Start');
    await typeRecord(page, '2026.14.3', 'Brass ship compass');
    await typeRecord(page, '2026-014-03', 'Compass in a wooden box');
    await press(page, /^Duplicates to check/);
    await press(page, 'Give new number');
    const record = page.getByLabel('Record', { exact: true });
    await record.selectOption({ label: (await record.locator('option', { hasText: pick }).textContent())! });
    await page.getByLabel('New number', { exact: true }).fill('2026.14.4');
    await press(page, 'Save');
    await expect(main(page).getByText('No duplicates to check.', { exact: true })).toBeVisible();
    await page.locator('header.topbar').getByRole('button', { name: 'Back', exact: true }).click(); // Back sits in header row 1 (kit frame)
    await press(page, 'Register');
    await expect(main(page).getByRole('button', { name: new RegExp(`2026\\.14\\.4.*${pick}|${pick}.*2026\\.14\\.4`) })
      .or(main(page).getByRole('row', { name: new RegExp(`2026\\.14\\.4.*${pick}`) }))).toHaveCount(1);
    await expect(main(page).getByText(other).first()).toBeVisible();
  });
}
