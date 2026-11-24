import { expect, test, type Locator, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import type { app } from '../../src/app/core';

const intake: typeof import('../../../shared/fixtures/intake/box.json') = JSON.parse(
  readFileSync(new URL('../../../shared/fixtures/intake/box.json', import.meta.url), 'utf8'),
);
type FakeWindow = Window & { __shell: typeof app };

async function tabTo(page: Page, target: Locator) {
  for (let step = 0; step < 55; step++) {
    if (await target.evaluate((element) => element === document.activeElement)) return;
    await page.keyboard.press('Tab');
  }
  await expect(target).toBeFocused();
}

test('reviews and approves three typed cards with the keyboard alone', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&device=available#/review');
  const screen = page.locator('[data-screen="S5"]');
  await expect(screen).toBeVisible();
  const fixtures = intake.cards.slice(0, 3);
  const ids = await page.evaluate(async (cards) => {
    const app = (window as FakeWindow).__shell;
    const ids: string[] = [];
    for (const card of cards) {
      const saved = await app.repo.saveCard({ transcript: card.transcript, side: 'typed' });
      ids.push(saved.id);
      app.demo!.scripts.push({
        match: card.fields.object_name.quote,
        steps: [{ text: JSON.stringify({ ...card.fields, donor_present: card.donor_present }) }],
      });
    }
    return ids;
  }, fixtures);
  const button = (name: string) => screen.getByRole('button', { name, exact: true });
  await tabTo(page, screen.getByRole('button', { name: new RegExp(fixtures[0]!.fields.number.value) }).first());
  await page.keyboard.press('Enter');
  for (const [index, fixture] of fixtures.entries()) {
    await expect(page).toHaveURL(new RegExp(`/review/${ids[index]}$`));
    await tabTo(page, button('Find fields in card text'));
    await page.keyboard.press('Enter');
    await expect(screen.getByLabel('Number', { exact: true })).toHaveValue(fixture.fields.number.value);
    for (const label of ['Number', 'Object name', 'Date received', 'Description', 'Place on the card']) {
      const field = screen.getByLabel(label, { exact: true });
      await tabTo(page, field);
      await page.keyboard.press('Enter');
      await expect(field.locator('..').getByText('Approved', { exact: true })).toBeVisible();
    }
    await tabTo(page, button('Approve card'));
    await page.keyboard.press('Enter');
    await expect(button('View sources')).toBeVisible();
    if (index < fixtures.length - 1) await page.keyboard.press('ArrowRight');
  }
  await page.keyboard.press('ArrowLeft');
  await expect(page).toHaveURL(new RegExp(`/review/${ids[1]}$`));
  const states = await page.evaluate(async () =>
    (await (window as FakeWindow).__shell.repo.registerRecords()).cards.map(({ state }) => state),
  );
  expect(states).toEqual(['approved', 'approved', 'approved']);
});
