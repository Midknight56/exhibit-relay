// A phone model answered "1. **Circle**" on the model screen's Try it, and the screen showed the asterisks (Pixel,
// 25 Nov 2026). A model's own words are shown as plain text, on Try it and in a drafted description.
import { expect, test, type Page } from '@playwright/test';

test('Try it shows the model answer without markdown marks', async ({ page }) => {
  const answer = encodeURIComponent('1. **Circle**\n2. *Square*');
  await page.goto(`/?fake=1&seed=workspace&device=available&answer=${answer}#/model`);
  await page.getByRole('button', { name: 'Try it' }).click();
  const shown = page.locator('[data-try] .pre-line');
  await expect(shown).toBeVisible();
  expect(await shown.textContent()).toBe('1. Circle\n2. Square');
});

/** One approved object, and the fake model's next answer. */
async function objectWithDraft(page: Page, draft: string) {
  await page.goto('/?fake=1&seed=workspace&offline=1&device=available#/object');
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
  await page.evaluate((text) => {
    (window as any).__shell.demo.scripts.push({ match: '', steps: [{ text: JSON.stringify({ draft: text }) }] });
  }, draft);
  await object.getByRole('button', { name: 'Draft description', exact: true }).click();
  return object;
}

test('a drafted description shows and saves without markdown marks', async ({ page }) => {
  const object = await objectWithDraft(page, '**Folded paper fan** kept with the *register*.');
  const plain = 'Folded paper fan kept with the register.';
  await expect(object.locator('.card p')).toHaveText(plain);
  expect(await object.locator('.card p').textContent()).toBe(plain);
  await object.locator('.card').getByRole('button', { name: 'Approve', exact: true }).click();
  await expect(object.locator('.card')).toHaveCount(0);
  expect(await page.evaluate(() => JSON.stringify((window as any).__shell.repo.snap()))).not.toContain('**Folded');
  await expect(object.getByText(plain, { exact: true })).toBeVisible();
});
