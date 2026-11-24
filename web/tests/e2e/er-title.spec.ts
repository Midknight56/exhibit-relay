import { expect, test } from '@playwright/test';
import { home, review, setup } from './er-seed';

// The screen title (ScreenHead): Review moves focus to it for screen readers, so it takes focus without being a
// control: no focus box on it. A long title word at 200% text breaks with a hyphen where the browser can (hyphens).
test('the screen title takes focus with no focus box and breaks long words with a hyphen', async ({ page }) => {
  await setup(page);
  await home(page).getByRole('button', { name: 'Add cards', exact: true }).click();
  const capture = page.locator('[data-screen="S4"]');
  await capture.getByRole('button', { name: 'Type', exact: true }).click();
  await capture.getByLabel('Card text').fill('2026.20.9\nTest bowl');
  await capture.getByRole('button', { name: 'Save card' }).click();
  await expect(review(page)).toBeVisible();
  const title = review(page).locator('[data-head-title]');
  await expect(title).toBeFocused();
  // After a key press the browser draws focus rings (focus-visible), as it does for a keyboard user.
  await page.keyboard.press('Shift');
  await title.evaluate((el) => { (el as HTMLElement).blur(); (el as HTMLElement).focus(); });
  const look = await title.evaluate((el) => {
    const s = getComputedStyle(el);
    return { outline: s.outlineStyle, hyphens: s.hyphens };
  });
  expect(look).toEqual({ outline: 'none', hyphens: 'auto' });
});
