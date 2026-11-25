import { expect, test, type Page } from '@playwright/test';

// Two faults found elsewhere on 24 Nov 2026, checked on the web. (1) What goes up offered "Do not ask again" for the
// description draft and the batch compare, which must ask every time (as on Android: field finding, the draft, the
// compare). (2) A main button was off with no word on why.
test.use({ viewport: { width: 390, height: 844 } });

type FakeWindow = Window & { __shell: any };
const sheet = (page: Page) => page.getByRole('dialog', { name: 'What goes up' });

async function twoApproved(page: Page) {
  await page.goto('/?fake=1&seed=workspace#/home');
  await page.waitForSelector('[data-screen="S3"]');
  return page.evaluate(async () => {
    const repo = (window as FakeWindow).__shell.repo;
    const root = 'workspaces/' + repo.snap().workspace.id;
    const at = new Date().toISOString();
    const ids: string[] = [];
    for (const [number, name] of [['2026.13.1', 'Folded paper fan'], ['2026.13.2', 'Tin lantern']]) {
      const id = crypto.randomUUID();
      await repo.putDomainRecord(root + '/objects/' + id, { id, number, name, description: '', description_state: 'none', status: 'approved',
        card_ids: [], place_id: null, unknowns: null, created_at: at, updated_at: at, revision: 1 });
      ids.push(id);
    }
    return ids;
  });
}

/** The first cloud send asks age and country, then shows the payload. */
async function reachPayload(page: Page) {
  await expect(sheet(page)).toBeVisible();
  const on = sheet(page).getByRole('button', { name: 'Cloud help', exact: true });
  const send = sheet(page).getByRole('button', { name: 'Send', exact: true });
  await expect(on.or(send).or(sheet(page).getByLabel('Where do you live?')).first()).toBeVisible();
  if (await on.count()) await on.click();
  await expect(send.or(sheet(page).getByLabel('Where do you live?')).first()).toBeVisible();
  const country = sheet(page).getByLabel('Where do you live?');
  if (await country.count()) {
    await sheet(page).getByRole('button', { name: 'Yes', exact: true }).click();
    await country.selectOption('US');
    await sheet(page).getByRole('button', { name: 'Continue', exact: true }).click();
  }
  await expect(sheet(page).getByRole('button', { name: 'Send', exact: true })).toBeVisible();
}

test('the description draft asks every time: no Do not ask again', async ({ page }) => {
  const [first] = await twoApproved(page);
  await page.evaluate((id) => { location.hash = `#/object/${id}`; }, first!);
  await page.getByRole('button', { name: 'Draft description', exact: true }).click();
  await reachPayload(page);
  await expect(sheet(page).getByText('Do not ask again for this kind of text')).toHaveCount(0);
});

test('the batch compare asks every time: no Do not ask again', async ({ page }) => {
  await twoApproved(page);
  await page.evaluate(() => { location.hash = '#/duplicates'; });
  await page.getByRole('button', { name: 'Find possible matches', exact: true }).click();
  await reachPayload(page);
  await expect(sheet(page).getByText('Do not ask again for this kind of text')).toHaveCount(0);
});

test('setup says why Start is off', async ({ page }) => {
  await page.goto('/?fake=1#/setup');
  const start = page.getByRole('button', { name: 'Start', exact: true });
  await expect(start).toBeDisabled();
  await expect(page.getByText('Enter a workspace name.')).toBeVisible();
  await page.getByLabel('Workspace name').fill('East gallery');
  await expect(page.getByText('Enter a workspace name.')).toHaveCount(0);
  await expect(start).toBeEnabled();
});

test('review says why Approve card is off', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace#/review');
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(async () => {
    const card = await (window as FakeWindow).__shell.repo.saveCard({ transcript: '2026.14.3\nBrass ship compass', side: 'typed' });
    location.hash = '#/review/' + card.id;
  });
  await page.waitForSelector('#review-number');
  const approve = page.getByRole('button', { name: 'Approve card', exact: true });
  await expect(approve).toBeDisabled();
  await expect(page.getByText('Add a number.')).toBeVisible();
  await page.locator('#review-number').fill('2026.14.3');
  await expect(page.getByText('Add a number.')).toHaveCount(0);
  await expect(page.getByText('Add a name.')).toBeVisible();
  await page.locator('#review-object_name').fill('Brass ship compass');
  await expect(page.getByText('Add a name.')).toHaveCount(0);
  await expect(approve).toBeEnabled();
});

test('the workspace name sheet says why Save is off', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace#/more');
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(() => { location.hash = '#/more?sheet=workspace'; });
  const dialog = page.getByRole('dialog', { name: 'Workspace details' });
  await expect(dialog).toBeVisible();
  await expect(dialog.getByText('Enter a workspace name.')).toHaveCount(0);
  await dialog.getByLabel('Workspace name').fill('');
  await expect(dialog.getByText('Enter a workspace name.')).toBeVisible();
  await expect(dialog.getByRole('button', { name: 'Save', exact: true })).toBeDisabled();
});

test('the draft sheet shows the text to be sent whole, none of it to the side', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  const [first] = await twoApproved(page);
  await page.evaluate((id) => { location.hash = `#/object/${id}`; }, first!);
  await page.getByRole('button', { name: 'Draft description', exact: true }).click();
  await reachPayload(page);
  const hidden = await sheet(page).locator('[data-payload]').evaluate((el) => el.scrollWidth - el.clientWidth);
  expect(hidden, 'payload px hidden to the side').toBeLessThanOrEqual(1);
});

