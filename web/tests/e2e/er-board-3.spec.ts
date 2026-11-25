import { expect, test, type Page } from '@playwright/test';

// The 24 Nov 2026 Exhibit Relay board, three points the iPhone already draws: (1) the Review card's Fields heading is
// the serif title face at 20 (the picture and text headings are labels), (2) a proposed field shows Edit and Approve side
// by side, Approve filled, (3) the Register opens with Import, Locations and History as buttons in one row above Filter.
test.use({ viewport: { width: 390, height: 844 } });

type FakeWindow = Window & { __shell: any };

async function proposedReview(page: Page) {
  await page.goto('/?fake=1&seed=workspace&device=available#/review');
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(() => {
    const blank = { value: '', quote: '' };
    (window as FakeWindow).__shell.demo.scripts.push({ match: 'Brass ship compass', steps: [{ text: JSON.stringify({
      number: { value: '2026.14.3', quote: '2026.14.3' }, object_name: { value: 'Brass ship compass', quote: 'Brass ship compass' },
      date_received: { value: '2026-11-20', quote: '20 November 2026' }, description: blank,
      location_note: { value: 'Shelf B2', quote: 'Shelf B2' }, donor_present: false }) }] });
  });
  await page.evaluate(async () => {
    const card = await (window as FakeWindow).__shell.repo.saveCard({
      transcript: '2026.14.3\nBrass ship compass\nReceived 20 November 2026\nShelf B2', side: 'typed' });
    location.hash = '#/review/' + card.id;
  });
  await page.waitForSelector('#review-number');
  await page.getByRole('button', { name: 'Find fields in card text' }).click();
  await expect(page.getByText('Proposed').first()).toBeVisible();
}

const font = (page: Page, text: string) => page.locator('[data-screen="S5"] h2', { hasText: new RegExp(`^${text}$`) }).first()
  .evaluate((el) => { const s = getComputedStyle(el); return { family: s.fontFamily, size: s.fontSize }; });

test('the Fields heading is the serif title face at 20, the other headings are labels', async ({ page }) => {
  await proposedReview(page);
  const fields = await font(page, 'Fields');
  expect(fields.family).toContain('Newsreader');
  expect(fields.size).toBe('20px');
  const text = await font(page, 'Card text');
  expect(text.family).not.toContain('Newsreader');
  expect((await font(page, 'Card picture')).family).not.toContain('Newsreader');
});

test('a proposed field shows Edit and Approve side by side, Approve filled', async ({ page }) => {
  await proposedReview(page);
  const edit = page.locator('[data-screen="S5"]').getByRole('button', { name: 'Edit', exact: true }).first();
  const approve = page.locator('[data-screen="S5"]').getByRole('button', { name: 'Approve', exact: true }).first();
  const [e, a] = [await edit.boundingBox(), await approve.boundingBox()];
  expect(Math.abs(e!.y - a!.y)).toBeLessThan(1);
  expect(a!.x).toBeGreaterThan(e!.x + e!.width - 1);
  const fill = (button: typeof edit) => button.evaluate((el) => getComputedStyle(el).backgroundColor);
  const card = page.locator('[data-screen="S5"]').getByRole('button', { name: 'Approve card', exact: true });
  expect(await fill(approve)).toBe(await fill(card));
  expect(await fill(edit)).not.toBe(await fill(approve));
});

test('the Register opens with Import, Locations and History as one row of buttons above Filter', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&offline=1#/register');
  await page.waitForSelector('[data-screen=S11]');
  const screen = page.locator('[data-screen="S11"]');
  const filter = await screen.locator('#register-filter').boundingBox();
  const boxes = [];
  for (const [name, icon] of [['Import', 'upload_file'], ['Locations', 'location_on'], ['History', 'history']]) {
    const button = screen.getByRole('button', { name, exact: true });
    await expect(button).toBeVisible();
    await expect(button.locator(`svg[data-icon="${icon}"]`)).toHaveCount(1);
    boxes.push((await button.boundingBox())!);
  }
  expect(new Set(boxes.map((b) => Math.round(b.y))).size, `tops ${boxes.map((b) => b.y)}`).toBe(1);
  expect(boxes.every((b) => b.y + b.height <= filter!.y), `bottoms ${boxes.map((b) => b.y + b.height)} filter ${filter!.y}`).toBe(true);
});

test('a marked donor line keeps its tint and its lock in the card text', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&device=available#/review');
  await page.waitForSelector('main [data-screen]');
  await page.evaluate(async () => {
    const repo = (window as FakeWindow).__shell.repo;
    const card = await repo.saveCard({ transcript: '2026.14.3\nBrass ship compass\nGiven by Ada Moreau', side: 'typed' });
    await repo.setCardDonorLines(card.id, 'Given by Ada Moreau');
    location.hash = '#/review/' + card.id;
  });
  const line = page.locator('[data-screen="S5"] p.index-line[data-donor]');
  await expect(line).toHaveCount(1);
  await expect(line).toContainText('Given by Ada Moreau');
  await expect(line.locator('.lock-mark')).toHaveCount(1);
  const tinted = await line.evaluate((el) => [el, ...el.querySelectorAll('*')].some((node) => {
    const bg = getComputedStyle(node).backgroundColor;
    return bg !== 'rgba(0, 0, 0, 0)' && bg !== 'transparent';
  }));
  expect(tinted).toBe(true);
});
