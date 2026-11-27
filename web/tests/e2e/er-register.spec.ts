import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import type { app } from '../../src/app/core';
import { measure } from './phone-layout.mjs';

const intake: typeof import('../../../shared/fixtures/intake/box.json') = JSON.parse(
  readFileSync(new URL('../../../shared/fixtures/intake/box.json', import.meta.url), 'utf8'),
);
const home = (page: Page) => page.locator('[data-screen="S3"]');
const review = (page: Page) => page.locator('[data-screen="S5"]');
const register = (page: Page) => page.locator('[data-screen="S11"]');
type FakeWindow = Window & { __shell: typeof app };

async function checkPhone(page: Page) {
  if (test.info().project.name === 'phone') expect(await measure(page)).toEqual([]);
}

async function setup(page: Page, offline = false) {
  await page.goto(`/?fake=1&device=available${offline ? '&offline=1' : ''}#/setup`);
  await page.getByLabel('Workspace name').fill('East gallery');
  await page.getByRole('button', { name: 'Start', exact: true }).click();
  await expect(home(page)).toBeVisible();
}

async function approveTypedCards(page: Page, cards: typeof intake.cards) {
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

test('approves six cards, merges the duplicate, checks proof, moves an object and exports CSV', async ({ page }) => {
  await setup(page);
  await approveTypedCards(page, intake.cards.slice(0, 6));
  const records = () => page.evaluate(() => (window as FakeWindow).__shell.repo.registerRecords());
  expect((await records()).cards.filter((row) => row.state === 'approved')).toHaveLength(6);
  await home(page).getByRole('button', { name: /Duplicates to check/ }).click();
  const duplicates = page.locator('[data-screen="S8"]');
  await expect(duplicates.getByText('Same number', { exact: true })).toBeVisible();
  await checkPhone(page);
  await duplicates.getByRole('button', { name: 'Merge', exact: true }).click();
  await expect.poll(async () => (await records()).objects.length).toBe(5);

  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  await home(page).getByRole('button', { name: /Unknowns/ }).click();
  const unknowns = page.locator('[data-screen="S10"]');
  await expect(unknowns.getByText('No date', { exact: true })).toHaveCount(1);
  await checkPhone(page);
  await unknowns.getByRole('button', { name: 'Open record' }).first().click();
  await expect(page.locator('[data-screen="S6"] article')).toBeVisible();
  await checkPhone(page);

  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  await home(page).getByRole('button', { name: 'Locations', exact: true }).click();
  const places = page.locator('[data-screen="S9"]');
  await places.getByLabel('Place name').fill('East room');
  await places.getByRole('button', { name: 'Add place', exact: true }).click();
  await expect.poll(async () => (await records()).places.length).toBe(1);
  await checkPhone(page);
  const current = await records();
  await places.getByLabel('Object record', { exact: true }).selectOption(current.objects[0]!.id);
  await places.getByLabel('Move to', { exact: true }).selectOption(current.places[0]!.id);
  await places.getByRole('button', { name: 'Move', exact: true }).click();
  await expect.poll(async () => (await records()).objects.find(({ id }) => id === current.objects[0]!.id)?.place_id)
    .toBe(current.places[0]!.id);

  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  await home(page).getByRole('button', { name: 'Register', exact: true }).click();
  await expect(register(page).getByRole('button', { name: 'Export CSV' })).toBeVisible();
  await checkPhone(page);
  const download = page.waitForEvent('download');
  await register(page).getByRole('button', { name: 'Export CSV' }).click();
  const csv = await download;
  expect(csv.suggestedFilename()).toMatch(/\.csv$/);
  const contents = readFileSync((await csv.path())!, 'utf8');
  expect(contents.split('\r\n').filter(Boolean)).toHaveLength(6);
  expect(contents).toContain(current.places[0]!.label);
  expect(contents).not.toContain(current.places[0]!.id);

  await page.evaluate(() => {
    window.print = () => { document.body.dataset.printCalled = '1'; };
  });
  await register(page).getByRole('button', { name: 'Export PDF' }).click();
  await expect(page.locator('body')).toHaveAttribute('data-print-called', '1');
  await page.emulateMedia({ media: 'print' });
  await expect(register(page).getByRole('table')).toBeVisible();
  await expect(register(page).getByRole('table').getByRole('row')).toHaveCount(6);
  await expect(register(page).getByRole('button', { name: 'Export PDF' })).toBeHidden();
  await page.emulateMedia({ media: 'screen' });

  await register(page).getByRole('button', { name: 'History', exact: true }).click();
  const changes = page.locator('[data-screen="S13"]');
  await changes.getByLabel('Filter by record').selectOption(current.objects[0]!.id);
  await expect(changes.getByRole('list', { name: 'Changes' }).getByText('East room', { exact: true })).toBeVisible();
  await checkPhone(page);
});

test('queues F5 offline, drafts F4 on the device and lists bad CSV rows', async ({ page, context }) => {
  await setup(page, true);
  await context.setOffline(true);
  await approveTypedCards(page, intake.cards.slice(0, 2));
  await home(page).getByRole('button', { name: /Duplicates to check/ }).click();
  await page.locator('[data-screen="S8"]').getByRole('button', { name: 'Find possible matches' }).click();
  await expect.poll(() => page.evaluate(async () => {
    const { hybrid } = (window as FakeWindow).__shell;
    return (await hybrid.jobs.list()).map(({ kind, status }) => ({ kind, status }));
  })).toContainEqual({ kind: 'f5_pairs', status: 'waiting' });

  await page.evaluate(() => {
    const { demo } = (window as FakeWindow).__shell;
    demo!.scripts.push({ match: '', steps: [
      { text: '{"draft":"It has 777 marks."}' },
      { text: '{"draft":"The object has a paper label."}' },
    ] });
  });
  const id = await page.evaluate(async () => {
    const rows = await (window as FakeWindow).__shell.repo.registerRecords();
    return rows.objects.find((row) => row.name === 'Folded paper fan')!.id;
  });
  await page.evaluate((id) => { location.hash = `#/object/${id}`; }, id);
  const object = page.locator('[data-screen="S6"]');
  await object.getByRole('button', { name: 'Draft description' }).click();
  await expect(object.getByRole('alert')).toHaveText('The draft used a number outside the approved fields.');
  await expect(object.getByText('Draft', { exact: true })).toHaveCount(0);
  await object.getByRole('button', { name: 'Draft description' }).click();
  await expect(object.getByText('The object has a paper label.', { exact: true })).toBeVisible();
  await expect(object.getByText('Draft', { exact: true })).toBeVisible();
  expect(await page.evaluate(() => (window as FakeWindow).__shell.demo!.calls.map(({ source }) => source)))
    .toEqual(['device', 'device', 'device', 'device']);
  await object.getByRole('button', { name: 'Approve', exact: true }).click();
  await expect(object.getByText('Draft', { exact: true })).toHaveCount(0);
  await expect(object.getByText('The object has a paper label.', { exact: true })).toBeVisible();

  await page.evaluate(() => { location.hash = '#/import'; });
  const importer = page.locator('[data-screen="S12"]');
  await importer.getByLabel('Choose CSV file').setInputFiles({
    name: 'intake.csv', mimeType: 'text/csv',
    buffer: Buffer.from('number,name,description,place\n2030.1,Fan,,\n2030-1,Fan copy,,\n,No number,,\n2030.2,Cup,,Missing room\n' +
      intake.cards[0]!.fields.number.value + ',Existing number,,\n'),
  });
  await importer.getByRole('button', { name: 'Preview', exact: true }).click();
  for (const [line, reason] of [
    [3, 'This number already appears in the file.'], [4, 'Add a number.'], [5, 'That place could not be found.'],
  ] as const) {
    await expect(importer.getByText(`Row ${line}`, { exact: true })).toBeVisible();
    await expect(importer.getByText(reason, { exact: true })).toBeVisible();
  }
  await checkPhone(page);
  await importer.getByRole('button', { name: 'Import', exact: true }).click();
  await expect(importer.getByRole('status')).toContainText('Number groups · 1 record');
});
