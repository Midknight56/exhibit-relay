// While the model writes a description the screen says Writing. It said Reading (25 Nov 2026, seen in a film take). The
// model is held open, so the busy words stay on screen.
import { expect, test } from '@playwright/test';

test('a description being drafted says Writing', async ({ page }) => {
  await page.goto('/?fake=1&seed=workspace&device=available&offline=1#/object');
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
  await expect(object.getByRole('button', { name: 'Draft description', exact: true })).toBeVisible();
  await page.evaluate(() => {
    const never = () => new Promise<never>(() => {});
    (window as any).__shell.demo.model = () => ({ generate: never, stream: never });
  });
  await object.getByRole('button', { name: 'Draft description', exact: true }).click();
  const busy = page.locator('[data-screen="S6"] [role="status"] strong');
  await expect(busy).toHaveText('Writing');
});
