import { expect, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import type { app } from '../../src/app/core';

// Six approved typed cards from the intake fixture (two share a number), for the screens with tags.
const intake: typeof import('../../../shared/fixtures/intake/box.json') = JSON.parse(
  readFileSync(new URL('../../../shared/fixtures/intake/box.json', import.meta.url), 'utf8'),
);
export const theme = JSON.parse(readFileSync(new URL('../../../shared/tables/theme.json', import.meta.url), 'utf8'));
export const ER_ROLES = ['hair', 'tag_paper', 'tag_ink', 'tag_device', 'duplicate', 'approved'];
export const home = (page: Page) => page.locator('[data-screen="S3"]');
export const review = (page: Page) => page.locator('[data-screen="S5"]');
type FakeWindow = Window & { __shell: typeof app };

export async function setup(page: Page) {
  await page.goto('/?fake=1&device=available#/setup');
  await page.getByLabel('Workspace name').fill('East gallery');
  await page.getByRole('button', { name: 'Start', exact: true }).click();
  await expect(home(page)).toBeVisible();
  const cards = intake.cards.slice(0, 6);
  await page.evaluate((examples) => {
    const { demo } = (window as FakeWindow).__shell;
    for (const card of examples) demo!.scripts.push({
      match: card.fields.object_name.quote,
      steps: [{ text: JSON.stringify({ ...card.fields, donor_present: card.donor_present }) }],
    });
  }, cards);
  for (const card of cards) {
    await home(page).getByRole('button', { name: 'Add cards', exact: true }).click();
    const capture = page.locator('[data-screen="S4"]');
    await capture.getByRole('button', { name: 'Type', exact: true }).click();
    await capture.getByLabel('Card text').fill(card.transcript);
    await capture.getByRole('button', { name: 'Save card' }).click();
    await review(page).getByRole('button', { name: 'Find fields in card text' }).click();
    await expect(review(page).getByLabel('Object name')).toHaveValue(card.fields.object_name.value);
    await review(page).getByRole('button', { name: 'Approve card', exact: true }).click();
    await expect(review(page).getByRole('button', { name: 'View sources' })).toBeVisible();
    await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  }
}

