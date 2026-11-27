import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

// The walk in docs/JUDGES.md, pressed button by button, with one picture per step.
// The test build's fake model gets the answers a real model would give for these two cards.
export const walk = {
  workspace: 'Harbour museum',
  donor: 'Given by Ada Moreau',
  cards: [
    {
      text: '2026.14.3\nBrass ship compass\nReceived 20 November 2026\nGiven by Ada Moreau\nShelf B2',
      name: 'Brass ship compass',
      answer: {
        number: { value: '2026.14.3', quote: '2026.14.3' },
        object_name: { value: 'Brass ship compass', quote: 'Brass ship compass' },
        date_received: { value: '2026-11-20', quote: '20 November 2026' },
        description: { value: '', quote: '' },
        location_note: { value: 'Shelf B2', quote: 'Shelf B2' },
        donor_present: true,
      },
    },
    {
      text: '2026-014-03\nCompass in a wooden box\nShelf B2',
      name: 'Compass in a wooden box',
      answer: {
        number: { value: '2026-014-03', quote: '2026-014-03' },
        object_name: { value: 'Compass in a wooden box', quote: 'Compass in a wooden box' },
        date_received: { value: '', quote: '' },
        description: { value: '', quote: '' },
        location_note: { value: 'Shelf B2', quote: 'Shelf B2' },
        donor_present: false,
      },
    },
  ],
  newNumber: '2026.14.4',
  draft: 'The compass is made of brass.',
  place: 'Shelf B2',
  csv: 'old-register.csv',
} as const;

/** Adds scripted answers to the test build's model factory before the app imports it. */
export async function scriptModel(page: Page, scripts: Array<{ match: string; text: string }>) {
  await page.route(/\/assets\/demoBackend-[^/]+\.js$/, async (route) => {
    const original = new URL(route.request().url());
    original.searchParams.set('original', '1');
    const steps = scripts.map(({ match, text }) => ({ match, steps: [{ text }] }));
    await route.fulfill({
      contentType: 'text/javascript',
      body: `
        import { createDemoBackend as originalFactory } from ${JSON.stringify(original.href)};
        export { demoLanguageModel } from ${JSON.stringify(original.href)};
        export function createDemoBackend(options) {
          const demo = originalFactory(options);
          demo.scripts.push(...${JSON.stringify(steps)});
          return demo;
        }
      `,
    });
  });
}

const main = (page: Page) => page.getByRole('main');
const button = (page: Page, name: string | RegExp) =>
  main(page).getByRole('button', typeof name === 'string' ? { name, exact: true } : { name }).first();
const heading = (page: Page, name: string) => main(page).getByRole('heading', { name, exact: true });
// A register row: the number alone on desktop, the number and the name on a phone.
const row = (number: string) => new RegExp(`^${number.replace(/\./g, '\\.')}(\\s|$)`);
const words = (page: Page, text: string) => main(page).getByText(text, { exact: true });

test('a judge can follow the web walk from the tour to More', async ({ page }, info) => {
  test.setTimeout(180_000);
  const step = (n: number, title: string, action: (picture: () => Promise<Buffer>) => Promise<void>) =>
    test.step(`${n}. ${title}`, () => action(async () => {
      // UPDATE_JUDGE_SHOTS=1 (the kit picture maker): the screens go to docs/screens/judge. A contest picture shows the
      // top half of the screen large, so what a step is about stands just under the header.
      const forPictures = process.env.UPDATE_JUDGE_SHOTS === '1';
      const about = forPictures ? ({ 4: 'Card text', 5: 'Fields', 9: 'Draft', 12: 'Rows ready to import' } as Record<number, string>)[n] : undefined;
      if (about) await main(page).getByText(about, { exact: about !== 'Rows ready to import' }).first().evaluate((el) => {
        // Room below the page lets the last card of a screen reach the top too; it is taken away after the picture.
        document.body.style.paddingBottom = '100vh';
        (el.closest('.card') ?? el).scrollIntoView({ block: 'start' });
        window.scrollBy(0, -(document.querySelector('.topbar')!.getBoundingClientRect().height + 12));
      });
      else if (forPictures) await page.evaluate((keep) => { if (!keep) window.scrollTo(0, 0); }, n === 3);
      const shot = await page.screenshot({
        path: resolve('..', 'docs', ...(forPictures ? ['screens', 'judge', `${String(n).padStart(2, '0')}.png`] : ['judge-walk', info.project.name, `step-${n}.png`])),
        fullPage: false,
        animations: 'disabled',
      });
      if (forPictures) await page.evaluate(() => { document.body.style.paddingBottom = ''; });
      return shot;
    }));
  const press = (name: string | RegExp) => button(page, name).click();
  const check = (name: string) => expect(heading(page, name)).toBeVisible();
  // On a phone the tabs hide while the keyboard is open: close it first, as a person would.
  const home = async () => {
    await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
    await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  };
  const [first, second] = walk.cards;

  await scriptModel(page, [
    ...walk.cards.map((card) => ({ match: card.name, text: JSON.stringify(card.answer) })),
    { match: 'Write one or two plain sentences', text: JSON.stringify({ draft: walk.draft }) },
  ]);
  await page.goto('/?fake=1&device=available');

  async function typeCard(text: string) {
    await press('Add cards');
    await check('Add cards');
    await page.locator('[data-screen="S4"]').getByRole('button', { name: 'Type', exact: true }).click();
    await page.getByLabel('Card text', { exact: true }).fill(text);
    await press('Save card');
    await check('Review card');
  }
  async function findFields(card: (typeof walk.cards)[number]) {
    await press('Find fields in card text');
    await expect(page.getByLabel('Number', { exact: true })).toHaveValue(card.answer.number.value);
    await expect(page.getByLabel('Object name', { exact: true })).toHaveValue(card.name);
  }

  await step(1, 'Take the tour', async (picture) => {
    await check('From a box to a register.');
    await press('Next');
    await check('Keep donor lines private.');
    await press('Next');
    await check('Find what is wrong.');
    await picture();
  });
  await step(2, 'Set up your workspace', async (picture) => {
    await press('Start');
    await check('Set up your workspace');
    await page.getByLabel('Workspace name', { exact: true }).fill(walk.workspace);
    await expect(page.getByLabel('Numbering pattern', { exact: true })).toHaveValue('year.lot.item');
    await picture();
    await press('Start');
    await check('Home');
  });
  await step(3, 'Type the first card', async (picture) => {
    await typeCard(first.text);
    await expect(main(page).getByText(walk.donor).first()).toBeVisible();
    await picture();
  });
  await step(4, 'Mark the donor line', async (picture) => {
    await press('Mark the donor line');
    const line = page.getByRole('checkbox', { name: walk.donor, exact: true });
    await line.click();
    await expect(line).toBeChecked();
    await picture();
    await press('Mark the donor line');
  });
  await step(5, 'Find the fields and approve the card', async (picture) => {
    await findFields(first);
    await expect(page.getByLabel('Date received', { exact: true })).toHaveValue(first.answer.date_received.value);
    await expect(main(page).getByText(`Words on the card ${first.answer.date_received.quote}`)).toBeVisible();
    await heading(page, 'Fields').scrollIntoViewIfNeeded();
    await picture();
    await press('Approve card');
    await expect(main(page).getByText('Approved', { exact: true })).toHaveCount(5);
  });
  await step(6, 'Read the sources', async (picture) => {
    await press('View sources');
    await check('Sources');
    await expect(main(page).getByText(first.answer.date_received.quote).first()).toBeVisible();
    await picture();
    await home();
  });
  await step(7, 'Type a second card with a near same number', async (picture) => {
    await typeCard(second.text);
    await findFields(second);
    await picture();
    await press('Approve card');
    await expect(button(page, 'View sources')).toBeVisible();
    await home();
  });
  await step(8, 'Give the second record a new number', async (picture) => {
    await expect(button(page, /^Duplicates to check/)).toContainText('1');
    await press(/^Duplicates to check/);
    await check('Duplicates');
    await check('Similar numbers');
    await expect(main(page).getByText(second.answer.number.value).first()).toBeVisible();
    await expect(main(page).getByText(first.answer.number.value).first()).toBeVisible();
    await press('Give new number');
    const record = page.getByLabel('Record', { exact: true });
    await record.selectOption({ label: (await record.locator('option', { hasText: second.name }).textContent())! });
    await page.getByLabel('New number', { exact: true }).fill(walk.newNumber);
    await picture();
    await press('Save');
    await expect(words(page, 'No duplicates to check.')).toBeVisible();
    await home();
  });
  await step(9, 'Draft a description and approve the record', async (picture) => {
    await press('Register');
    await check('Register');
    await press(row(first.answer.number.value));
    await check('Object record');
    await check(first.name);
    await press('Draft description');
    // Cloud help is off, so the app asks first; Not now keeps the draft on this device.
    const ask = page.getByRole('dialog', { name: 'What goes up' });
    await expect(ask.getByText('Cloud help is off. Turn it on to send this.')).toBeVisible();
    await ask.getByRole('button', { name: 'Not now', exact: true }).click();
    await expect(words(page, walk.draft)).toBeVisible();
    await expect(main(page).getByText('Draft', { exact: true }).first()).toBeVisible();
    await picture();
    await press('Approve');
    await expect(words(page, walk.draft)).toBeVisible();
  });
  await step(10, 'Put both objects on a shelf', async (picture) => {
    await home();
    await press('Locations');
    await check('Locations');
    await page.getByLabel('Place name', { exact: true }).fill(walk.place);
    await press('Add place');
    for (const number of [first.answer.number.value, walk.newNumber]) {
      const record = page.getByLabel('Object record', { exact: true });
      await record.selectOption({ label: (await record.locator('option', { hasText: number }).first().textContent())! });
      const to = page.getByLabel('Move to', { exact: true });
      await to.selectOption({ label: walk.place });
      await press('Move');
    }
    await expect(main(page).getByText(walk.place).first()).toBeVisible();
    await heading(page, 'Places').scrollIntoViewIfNeeded();
    await picture();
    await home();
  });
  await step(11, 'Check what is still unknown', async (picture) => {
    await expect(button(page, /^Unknowns/)).toContainText('1');
    await press(/^Unknowns/);
    await check('Unknowns');
    await expect(main(page).getByText(second.name).first()).toBeVisible();
    await picture();
    await home();
  });
  await step(12, 'Bring in an old list', async (picture) => {
    await press('Register');
    await press('Import');
    await check('Import');
    const csv = readFileSync(resolve('public', walk.csv));
    await page.getByLabel('Choose CSV file', { exact: true }).setInputFiles({ name: walk.csv, mimeType: 'text/csv', buffer: csv });
    await press('Preview');
    await expect(main(page).getByText('Rows ready to import: 2', { exact: true })).toBeVisible();
    await expect(main(page).getByText('Rows to fix: 3', { exact: true })).toBeVisible();
    await picture();
    await press('Import');
    await expect(main(page).getByText('Done', { exact: false }).first()).toBeVisible();
  });
  await step(13, 'Export the register', async (picture) => {
    await page.locator('header.topbar').getByRole('button', { name: 'Back', exact: true }).click(); // Back sits in header row 1 (kit frame)
    await check('Register');
    await expect(button(page, row(walk.newNumber))).toBeVisible();
    const [download] = await Promise.all([page.waitForEvent('download'), press('Export CSV')]);
    const text = readFileSync(await download.path(), 'utf8');
    expect(text).toContain(first.answer.number.value);
    expect(text).not.toContain(walk.donor);
    await picture();
  });
  await step(14, 'Read the history', async (picture) => {
    await press('History');
    await check('History');
    await expect(main(page).getByRole('listitem').first()).toBeVisible();
    await picture();
  });
  await step(15, 'Look through More', async (picture) => {
    await page.getByRole('button', { name: 'More', exact: true }).first().click();
    await check('More');
    await expect(page.getByRole('switch', { name: 'Cloud help', exact: true })).not.toBeChecked();
    await press('What goes up');
    await check('What goes up');
    await picture();
    await page.locator('header.topbar').getByRole('button', { name: 'Back', exact: true }).click(); // Back sits in header row 1 (kit frame)
    await press('Ledger');
    await check('Ledger');
    await page.locator('header.topbar').getByRole('button', { name: 'Back', exact: true }).click(); // Back sits in header row 1 (kit frame)
  });
});
