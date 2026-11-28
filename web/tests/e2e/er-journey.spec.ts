import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import type { app } from '../../src/app/core';

const intake: typeof import('../../../shared/fixtures/intake/box.json') = JSON.parse(
  readFileSync(new URL('../../../shared/fixtures/intake/box.json', import.meta.url), 'utf8'),
);
type FakeWindow = Window & { __shell: typeof app };
const review = (page: Page) => page.locator('[data-screen="S5"]');
const capture = (page: Page) => page.locator('[data-screen="S4"]');
const photoCheck = 'Check these words against the photo.';
const photo = (name: string) => ({
  name, mimeType: 'image/png',
  buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j3ioAAAAASUVORK5CYII=', 'base64'),
});

async function setup(page: Page, query: string) {
  await page.goto(`/?fake=1&${query}#/setup`);
  await page.getByLabel('Workspace name').fill('East gallery');
  await expect(page.getByLabel('Numbering pattern')).toHaveValue('year.lot.item');
  await page.getByLabel('Numbering pattern').fill('year.item');
  await page.getByRole('button', { name: 'Start', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Add cards' })).toBeVisible();
  await expect.poll(() => page.evaluate(async () =>
    (await (window as FakeWindow).__shell.repo.registerRecords()).settings[0]?.pattern,
  )).toBe('year.item');
}

async function typeCard(page: Page, transcript: string) {
  await page.getByRole('button', { name: 'Add cards', exact: true }).click();
  await capture(page).getByRole('button', { name: 'Type', exact: true }).click();
  await capture(page).getByLabel('Card text').fill(transcript);
  await capture(page).getByRole('button', { name: 'Save card' }).click();
  await expect(review(page)).toBeVisible();
}

test('six intake cards go from setup to review, approval and source lines', async ({ page }) => {
  await setup(page, 'device=available');
  const fixtures = intake.cards.slice(0, 6);
  await page.evaluate(async ({ cards, places }) => {
    const app = (window as FakeWindow).__shell;
    const ws = app.repo.snap().workspace!;
    for (const place of places) await app.repo.putDomainRecord(`workspaces/${ws.id}/places/${place.id}`, place);
    for (const card of cards) app.demo!.scripts.push({
      match: card.fields.object_name.quote,
      steps: [{ text: JSON.stringify({ ...card.fields, donor_present: card.donor_present }) }],
    });
  }, { cards: fixtures, places: intake.places });

  for (const [index, card] of fixtures.entries()) {
    await typeCard(page, card.transcript);
    const fixture = intake.objects[index]!;
    await page.evaluate(async (object) => {
      const app = (window as FakeWindow).__shell;
      const id = location.hash.split('/').at(-1)!;
      const ws = app.repo.snap().workspace!;
      await app.repo.putDomainRecord(`workspaces/${ws.id}/objects/${object.id}`, { ...object, card_ids: [id] });
    }, fixture);
    await review(page).getByRole('button', { name: 'Find fields in card text' }).click();
    await expect(review(page).getByText(card.fields.object_name.value, { exact: true }).first()).toBeVisible();
    if (index === 0) {
      await expect(review(page).locator('mark').filter({ hasText: card.fields.number.quote })).toBeVisible();
    }
    await review(page).getByRole('button', { name: 'Approve card', exact: true }).click();
    await expect(review(page).getByRole('button', { name: 'View sources' })).toBeVisible();
    if (index === 0) {
      await review(page).getByRole('button', { name: 'View sources' }).click();
      await expect(page.locator('[data-screen="S7"]').getByText('Received 20 November 2026', { exact: true })).toBeVisible();
      await page.getByRole('button', { name: 'Open card' }).first().click();
      await expect(review(page)).toBeVisible();
    }
    await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  }
  const tile = (name: string, n: number) => expect(page.getByRole('button', { name: new RegExp(name) })).toContainText(String(n));
  await tile('Cards waiting', 0);
  await tile('Records in review', 0);
  await tile('Duplicates to check', 1);
  await tile('Unknowns', 1);
});

test('offers typing without a device model and saves while offline', async ({ page, context }) => {
  await setup(page, 'offline=1');
  await context.setOffline(true);
  await page.getByRole('button', { name: 'Add cards', exact: true }).click();
  await expect(capture(page).getByText('Reading is unavailable on this device. Type the card.')).toBeVisible();
  await capture(page).getByRole('button', { name: 'Type', exact: true }).click();
  await capture(page).getByLabel('Card text').fill('A typed card');
  await capture(page).getByRole('button', { name: 'Save card' }).click();
  await expect(review(page).getByText('A typed card')).toBeVisible();
  await expect(review(page).getByLabel('Number', { exact: true })).toHaveValue('');
});

test('offers typing after empty picture text and blanks all refused proposals', async ({ page }) => {
  await setup(page, 'device=available');
  const fixture = intake.cards[0]!;
  await page.evaluate(({ fields, transcript }) => {
    const app = (window as FakeWindow).__shell;
    const bad = Object.fromEntries(Object.keys(fields).map((name) => [name, { value: 'Invented', quote: 'Missing quote' }]));
    app.demo!.scripts.push(
      { match: transcript, steps: [{ text: JSON.stringify({ ...bad, donor_present: false }) }] },
      { match: '', steps: [{ text: '{"text":""}' }] },
    );
  }, fixture);
  await page.getByRole('button', { name: 'Add cards', exact: true }).click();
  await capture(page).locator('input[type=file]').first().setInputFiles(photo('card.png'));
  await expect(capture(page).getByText('Could not read the picture. Type the card.')).toBeVisible();
  await capture(page).getByRole('button', { name: 'Type', exact: true }).click();
  await capture(page).getByLabel('Card text').fill(fixture.transcript);
  await expect(capture(page).getByText(photoCheck)).toHaveCount(0);
  await capture(page).getByRole('button', { name: 'Save card' }).click();
  await review(page).getByRole('button', { name: 'Find fields in card text' }).click();
  await expect(review(page).getByText('No date on the card.', { exact: true })).toBeVisible();
  await expect(review(page).getByText('Not on the card.', { exact: true })).toHaveCount(4);
  await expect(review(page).getByText('That value does not match the words on the card.')).toHaveCount(0);
  for (const label of ['Number', 'Object name', 'Date received', 'Description', 'Place on the card']) {
    await expect(review(page).getByLabel(label, { exact: true })).toHaveValue('');
  }
});

test('shows a neutral hint for fields left empty by the reader', async ({ page }) => {
  await setup(page, 'device=available');
  await page.evaluate(() => {
    (window as FakeWindow).__shell.demo!.scripts.push({
      match: 'Watch stand',
      steps: [{ text: JSON.stringify({
        number: { value: '62.18.1', quote: '62.18.1' },
        object_name: { value: 'Watch stand', quote: 'Watch stand' },
        date_received: { value: '', quote: '' },
        description: { value: 'Ivory, 1800–1820', quote: 'Ivory, 1800–1820' },
        location_note: { value: '', quote: '' },
        donor_present: false,
      }) }],
    });
  });
  await typeCard(page, '62.18.1\nWatch stand\nIvory, 1800–1820\nRogers Fund, 1962');
  const screen = review(page);
  await expect(screen.getByText('No date on the card.')).toHaveCount(0);
  await screen.getByRole('button', { name: 'Find fields in card text' }).click();
  const date = screen.getByLabel('Date received', { exact: true });
  await expect(date.locator('..').locator('.small')).toHaveText('No date on the card.');
  await expect(date).toHaveValue('');
  await expect(date).toHaveAccessibleDescription('No date on the card.');
  await expect(date).not.toHaveAttribute('aria-invalid', 'true');
  await expect(screen.getByLabel('Place on the card', { exact: true }).locator('..').locator('.small'))
    .toHaveText('Not on the card.');
  await expect(screen.getByLabel('Description', { exact: true })).toHaveValue('Ivory, 1800–1820');
  await expect(screen.getByText('That value does not match the words on the card.')).toHaveCount(0);
});

test('checks each photo in a batch next to its card text', async ({ page }) => {
  await setup(page, 'device=available');
  const reads = ['ab  07', 'L0T 1-2O', 'Received'];
  await page.evaluate((reads) => {
    (window as FakeWindow).__shell.demo!.scripts.push({
      match: 'Copy the visible text on the card',
      steps: reads.map((text, index) => ({ text: JSON.stringify({ text }), source: index === 1 ? 'cloud' : 'device' })),
    });
  }, reads);
  await page.getByRole('button', { name: 'Add cards', exact: true }).click();
  const screen = capture(page);
  const field = screen.getByLabel('Card text');
  const note = screen.locator('#capture-photo-check');
  await screen.locator('input[type=file]').first().setInputFiles(reads.map((_, i) => photo(`card-${i}.png`)));
  const cards = ['ab  O7', 'L0T l-2O', 'Recieved'];
  const digits = ['07', 'L0T, 1-2O', null];
  for (const [i, read] of reads.entries()) {
    await expect(field).toHaveValue(read);
    await expect(note.getByText(photoCheck)).toBeVisible();
    await expect(note).toContainText('The reader can change letters, numbers or spelling. Make the card text match the photo.');
    await field.fill(cards[i]!);
    if (digits[i]) await expect(note).toContainText(`Words with digits: ${digits[i]}`);
    else await expect(note).not.toContainText('Words with digits:');
    if (i === 1) {
      await field.evaluate((element, text) => {
        (element as HTMLTextAreaElement).value = text;
        element.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertFromPaste' }));
      }, cards[i]!);
      await expect(note).toHaveCount(0);
    }
    await screen.getByRole('button', { name: 'Confirm text' }).click();
  }
  await expect(review(page)).toBeVisible();
  await expect(note).toHaveCount(0);
});
