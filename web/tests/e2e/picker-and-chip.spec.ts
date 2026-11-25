import { expect, test } from '@playwright/test';

// The import screen's file picker is a button a finger and a keyboard can use, and the label that says where a card was
// read is only as wide as its words.
test.use({ viewport: { width: 390, height: 844 } });

test('Import: Choose CSV file is a button, reached by keyboard, that opens the file picker', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace#/import');
  const button = page.getByRole('button', { name: 'Choose CSV file', exact: true });
  await expect(button).toBeVisible();
  await button.focus();
  await expect(button).toBeFocused();
  const chooser = page.waitForEvent('filechooser');
  await page.keyboard.press('Enter');
  expect(await (await chooser).element().getAttribute('id')).toBe('import-csv');
});

test('Review card: the read label is only as wide as its words', async ({ page }) => {
  const text = ['2026.14.3', 'Brass ship compass', 'Shelf B2'].join('\n');
  const blank = { value: '', quote: '' };
  const answer = JSON.stringify({ number: { value: '2026.14.3', quote: '2026.14.3' },
    object_name: { value: 'Brass ship compass', quote: 'Brass ship compass' }, date_received: blank, description: blank,
    location_note: { value: 'Shelf B2', quote: 'Shelf B2' }, donor_present: false });
  await page.goto('/?fake=1&seed=workspace&device=available#/home');
  await page.waitForSelector('[data-screen="S3"]');
  await page.evaluate(async ({ text, answer }) => {
    const shell = (window as unknown as { __shell: any }).__shell;
    shell.demo.scripts.push({ match: 'Brass ship compass', steps: [{ text: answer }, { text: answer }] });
    const saved = await shell.repo.saveCard({ transcript: text, side: 'typed' });
    location.hash = '#/review/' + saved.id;
  }, { text, answer });
  await page.getByRole('button', { name: 'Find fields in card text', exact: true }).click();
  const chip = page.locator('main .chip.device', { hasText: 'On this device' });
  await expect(chip).toBeVisible();
  const wide = await chip.evaluate((el) => el.parentElement!.getBoundingClientRect().width);
  expect((await chip.boundingBox())!.width).toBeLessThan(wide * 0.6);
});
