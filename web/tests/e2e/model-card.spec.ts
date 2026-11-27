import { test, expect, type Page } from '@playwright/test';

test.use({ channel: 'chrome' });

function stallModelCheck(page: Page) {
  return page.addInitScript(() => {
    Object.defineProperty(globalThis, 'LanguageModel', {
      value: { availability: () => new Promise(() => {}), create: () => new Promise(() => {}) },
    });
  });
}

test.describe('a device that never answers', () => {
  test('the first tour card opens within 1500 ms', async ({ page }) => {
    await stallModelCheck(page);
    await page.goto('/', { waitUntil: 'commit' });
    const heading = page.getByRole('heading', { name: 'From a box to a register.', exact: true });
    const start = Date.now();
    try {
      await expect(heading).toBeVisible({ timeout: 1500 });
    } finally {
      await heading.waitFor({ timeout: 7000 });
      console.log(`First tour card visible after ${Date.now() - start} ms`);
    }
  });

  test('Check again shows feedback and disables the button while checking', async ({ page }) => {
    await stallModelCheck(page);
    await page.goto('/#/setup');
    await page.getByLabel('Workspace name').fill('Harbour museum');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await page.getByRole('navigation').getByRole('button', { name: 'More', exact: true }).click();
    await page.getByRole('button', { name: 'On device model', exact: true }).click();
    const screen = page.locator('[data-screen="S20"]');
    const check = screen.getByRole('button', { name: 'Check again', exact: true });
    await check.click();
    await expect(screen.getByText('Checking this device.', { exact: true })).toBeVisible({ timeout: 1500 });
    await expect(check).toBeDisabled();
    await expect(check).toBeEnabled({ timeout: 7000 });
    await expect(screen.getByText('Checking this device.', { exact: true })).toHaveCount(0);
  });
});

test('the unavailable model shows its reason and status', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&device=unavailable#/model');
  const screen = page.locator('[data-screen="S20"]');
  await expect(screen).toContainText('No on device model here.');
  await expect(screen.locator('[data-state="model-missing"]')).toBeInViewport();
});

test('the available model can be checked on this device', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&device=available#/model');
  const screen = page.locator('[data-screen="S20"]');
  await expect(screen.locator('[data-state="model-missing"]')).toHaveCount(0);
  await screen.getByRole('button', { name: 'Try it' }).click();
  await expect(screen).toContainText('On this device');
});

// With no model, "Check again" checks again and then says so by the button, and a screen reader reads it out; before,
// the press showed nothing.
test('Check again with no model says it is still missing, read out to screen readers', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&device=unavailable#/model');
  const screen = page.locator('[data-screen="S20"]');
  const live = screen.locator('[data-live="gate-check"]');
  await expect(live).toHaveAttribute('role', 'status');
  await expect(live).toHaveText('');
  await screen.getByRole('button', { name: 'Check again', exact: true }).click();
  await expect(live).toHaveText('Checked just now: still no on device model.');
  await expect(screen.locator('[data-line="still-none"]')).toBeVisible();
  await expect(screen.locator('[data-line="still-none"]')).toHaveText('Checked just now: still no on device model.');
});
