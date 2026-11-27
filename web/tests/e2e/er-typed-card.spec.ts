import { expect, test, type Page } from '@playwright/test';
import type { app } from '../../src/app/core';

type FakeWindow = Window & { __shell: typeof app; finishSignIn?: () => void };

// With no model, a person types the fields from the card and approves them. A typed value that is not on the card
// is refused before anything is saved, the same as on Android.
const main = (page: Page) => page.getByRole('main');
const press = (page: Page, name: string) => main(page).getByRole('button', { name, exact: true }).first().click();

async function start(page: Page, text: string, answer?: string) {
  const fakeAnswer = answer ? '&answer=' + encodeURIComponent(answer) : '';
  await page.goto('/?fake=1&device=unavailable' + fakeAnswer + '#/setup');
  if (answer) {
    await page.waitForFunction(() => (window as unknown as FakeWindow).__shell?.state.ready);
    // Hold the new account's workspace lookup until the first send preview is on screen.
    await page.evaluate(() => {
      const fake = window as unknown as FakeWindow;
      const { remote } = fake.__shell;
      const tree = remote.tree.bind(remote);
      const signIn = new Promise<void>(resolve => { fake.finishSignIn = resolve; });
      remote.tree = async (uid) => { await signIn; return tree(uid); };
    });
  }
  await page.getByLabel('Workspace name', { exact: true }).fill('Harbour museum');
  await press(page, 'Start');
  await press(page, 'Add cards');
  await page.locator('[data-screen="S4"]').getByRole('button', { name: 'Type', exact: true }).click();
  await page.getByLabel('Card text', { exact: true }).fill(text);
  await press(page, 'Save card');
}

test('the first Send fills fields after enabling Cloud help in the preview sheet', async ({ page }) => {
  const number = '2026.14.3';
  const name = 'Brass ship compass';
  const blank = { value: '', quote: '' };
  await start(page, `${number}\n${name}`, JSON.stringify({
    number: { value: number, quote: number }, object_name: { value: name, quote: name },
    date_received: blank, description: blank, location_note: blank, donor_present: false,
  }));

  await press(page, 'Find fields in card text');
  const sheet = page.getByRole('dialog', { name: 'What goes up' });
  await expect(sheet.getByText('Cloud help is off. Turn it on to send this.')).toBeVisible();
  await sheet.getByRole('button', { name: 'Cloud help', exact: true }).click();
  await sheet.getByRole('button', { name: 'Yes', exact: true }).click();
  await sheet.getByLabel('Where do you live?').selectOption({ label: 'Canada' });
  await sheet.getByRole('button', { name: 'Continue', exact: true }).click();
  await expect(sheet.locator('[data-payload]')).toContainText(name);
  await page.evaluate(() => (window as unknown as FakeWindow).finishSignIn!());
  await page.waitForFunction(() => (window as unknown as FakeWindow).__shell.state.account === 'anonymous');
  await sheet.getByRole('button', { name: 'Send', exact: true }).click();

  await expect(page.getByLabel('Number', { exact: true })).toHaveValue(number);
  await expect(page.getByLabel('Object name', { exact: true })).toHaveValue(name);
  const sides = await page.evaluate(() => (window as unknown as FakeWindow).__shell.demo!.calls.map(call => call.source));
  expect(sides).toEqual(['cloud']);
});

test('Not now and Close dismiss the card sheet without sending', async ({ page }) => {
  await start(page, '2026.14.3\nBrass ship compass');
  const sheet = page.getByRole('dialog', { name: 'What goes up' });
  const find = main(page).getByRole('button', { name: 'Find fields in card text', exact: true });
  for (const name of ['Not now', 'Close']) {
    await find.click();
    await sheet.getByRole('button', { name, exact: true }).click();
    await expect(sheet).toHaveCount(0);
    await expect(find).toBeEnabled();
  }
  await expect(page.getByLabel('Number', { exact: true })).toHaveValue('');
  expect(await page.evaluate(() => (window as unknown as FakeWindow).__shell.demo!.calls.length)).toBe(0);
});

test('a card typed by hand is approved with the words on the card', async ({ page }) => {
  await start(page, '2026.14.3\nBrass ship compass\nShelf B2');
  await expect(main(page).getByRole('button', { name: 'Approve card', exact: true })).toBeDisabled();
  await page.getByLabel('Number', { exact: true }).fill('2026.14.3');
  await page.getByLabel('Object name', { exact: true }).fill('Brass ship compass');
  await press(page, 'Approve card');
  await expect(main(page).getByText('Approved', { exact: true })).toHaveCount(5);
  await press(page, 'View sources');
  await expect(main(page).getByText('2026.14.3').first()).toBeVisible();
  await expect(main(page).getByText('Brass ship compass').first()).toBeVisible();
  await expect(main(page).getByText('No value recorded', { exact: true })).toHaveCount(3);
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
