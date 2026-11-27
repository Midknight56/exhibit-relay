// The judge steps say a drafted description shows which side answered ("On this device" / "In the cloud"), as every other
// model answer does. It showed only "Draft".
import { expect, test, type Page } from '@playwright/test';
import type { app } from '../../src/app/core';

const words = 'Folded paper fan kept with the register.';
const compassDraft = 'A brass ship compass is located on shelf B2.';
type TestWindow = Window & { __shell: typeof app };

/** One approved object with the fake model's next answer, and the draft asked for. */
async function askDraft(page: Page, query: string, sync = false) {
  await page.goto(`/?fake=1&device=available${query}${sync ? '#/setup' : '&seed=workspace#/object'}`);
  if (sync) {
    await page.getByLabel('Workspace name').fill('Harbour museum');
    await page.getByRole('button', { name: 'Start', exact: true }).click();
    await expect.poll(() => page.evaluate(() => {
      const { state } = (window as TestWindow).__shell;
      return { account: state.account, sync: state.consent.sync_on };
    })).toEqual({ account: 'anonymous', sync: true });
  }
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(async (withShelf) => {
    const { repo } = (window as TestWindow).__shell;
    const name = withShelf ? 'Brass ship compass' : 'Folded paper fan';
    const card = await repo.saveCard({ transcript: `2026.13.1\n${name}${withShelf ? '\nShelf B2' : ''}`, side: 'typed' });
    const blank = { value: '', quote: '' };
    const object = await repo.approveCard(card.id, { number: { value: '2026.13.1', quote: '2026.13.1' },
      object_name: { value: name, quote: name }, date_received: blank, description: blank,
      location_note: withShelf ? { value: 'Shelf B2', quote: 'Shelf B2' } : blank }, false);
    if (!object) throw new Error('Card approval failed');
    location.hash = '#/object/' + object.id;
  }, sync);
  const object = page.locator('[data-screen="S6"] article');
  await expect(object.getByRole('button', { name: 'Draft description', exact: true })).toBeVisible();
  await page.evaluate((text) => {
    (window as any).__shell.demo.scripts.push({ match: '', steps: [{ text: JSON.stringify({ draft: text }) }] });
  }, sync ? compassDraft : words);
  await object.getByRole('button', { name: 'Draft description', exact: true }).click();
  return object;
}

/** The first cloud send asks age and country, then shows the payload. */
async function send(page: Page) {
  const sheet = page.getByRole('dialog', { name: 'What goes up' });
  await expect(sheet).toBeVisible();
  const on = sheet.getByRole('button', { name: 'Cloud help', exact: true });
  const go = sheet.getByRole('button', { name: 'Send', exact: true });
  const country = sheet.getByLabel('Where do you live?');
  await expect(on.or(go).or(country).first()).toBeVisible();
  if (await on.count()) await on.click();
  await expect(go.or(country).first()).toBeVisible();
  if (await country.count()) {
    await sheet.getByRole('button', { name: 'Yes', exact: true }).click();
    await country.selectOption('US');
    await sheet.getByRole('button', { name: 'Continue', exact: true }).click();
  }
  await go.click();
}

test('a draft written on the device says so', async ({ page }) => {
  const object = await askDraft(page, '&offline=1');
  const draft = object.locator('.card', { hasText: words });
  await expect(draft).toBeVisible();
  await expect(draft.locator('[data-chip="device"]')).toHaveText('On this device');
  await expect(draft.locator('[data-chip="cloud"]')).toHaveCount(0);
  // The saved record carries no label: it is the person's record once approved.
  await draft.getByRole('button', { name: 'Approve', exact: true }).click();
  await expect(object.locator('.card')).toHaveCount(0);
  await expect(object.locator('[data-chip]')).toHaveCount(0);
});

test('a guest can approve a cloud draft with sync on', async ({ page }) => {
  const object = await askDraft(page, '', true);
  await send(page);
  const draft = object.locator('.card', { hasText: compassDraft });
  await expect(draft).toBeVisible();
  await expect(draft.locator('[data-chip="cloud"]')).toHaveText('In the cloud');
  await expect(draft.locator('[data-chip="device"]')).toHaveCount(0);
  await page.evaluate(async () => {
    const { repo, remote, store } = (window as TestWindow).__shell;
    const { workspace, register } = repo.snap();
    const record = register.objects[0]!;
    const path = `workspaces/${workspace!.id}/objects/${record.id}`;
    const waitForRemote = async () => {
      const end = Date.now() + 4000;
      while (Date.now() < end) {
        const saved = await remote.read(path);
        if (saved) return saved;
        await new Promise(resolve => setTimeout(resolve, 25));
      }
      throw new Error('The object did not reach sync');
    };
    const saved = await waitForRemote();
    const updated = { ...saved, revision: record.revision + 1, updated_at: new Date().toISOString() };
    const hash = async (value: Record<string, unknown>) => {
      const data = JSON.stringify(value, Object.keys(value).sort());
      return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(data))),
        part => part.toString(16).padStart(2, '0')).join('');
    };
    if (await remote.apply(path, await hash(saved), updated, await hash(updated)) !== 'ok') {
      throw new Error('Could not set up a concurrent record update');
    }
    const tx = store.tx.bind(store);
    store.tx = async (tables, write) => {
      if (tables.includes('private') && tables.includes('changes')) {
        store.tx = tx;
        await repo.pullChildren(remote);
      }
      return tx(tables, write);
    };
  });
  const approve = object.getByRole('button', { name: 'Approve', exact: true });
  await approve.click();
  await expect.poll(() => page.evaluate(async () => {
    const { objects } = await (window as TestWindow).__shell.repo.registerRecords();
    return objects.map(({ description, description_state, revision }) => ({ description, description_state, revision }));
  })).toEqual([{ description: compassDraft, description_state: 'approved', revision: 3 }]);
  await expect(approve).toHaveCount(0);
  await expect(object.getByText('Draft', { exact: true })).toHaveCount(0);
  await expect(object.getByText(compassDraft, { exact: true })).toBeVisible();
});

for (const scheme of ['light', 'dark'] as const) {
  test(`the draft's label fits at 320 px with text at 200%, ${scheme}`, async ({ page }, info) => {
    test.skip(info.project.name !== 'phone', 'Phone sizes are set here.');
    await page.emulateMedia({ colorScheme: scheme });
    await page.setViewportSize({ width: 320, height: 700 });
    const object = await askDraft(page, '&offline=1');
    const draft = object.locator('.card', { hasText: words });
    await expect(draft).toBeVisible();
    await page.evaluate(async () => {
      await document.fonts.ready;
      const els = [...document.querySelectorAll<HTMLElement>('body *')];
      const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
      els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * 2}px`, 'important'); });
      window.dispatchEvent(new Event('resize'));
    });
    await page.waitForTimeout(250);
    const fits = await draft.evaluate((card) => {
      const box = card.getBoundingClientRect();
      return [...card.querySelectorAll('.chip')].map((chip) => {
        const r = chip.getBoundingClientRect();
        return { words: chip.textContent, inside: r.left >= box.left - 1 && r.right <= box.right + 1 };
      });
    });
    expect(fits).toEqual([{ words: 'Draft', inside: true }, { words: 'On this device', inside: true }]);
    await draft.evaluate((el) => el.scrollIntoView({ block: 'center' }));
    await page.screenshot({ path: `test-results/draft-source/web-320-${scheme}.png` });
  });
}
