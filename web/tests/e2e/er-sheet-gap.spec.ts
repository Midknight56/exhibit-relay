import { expect, test } from '@playwright/test';

// A sheet's title keeps at least 12 px under the header row above it (Close and the status chips). At 320 px with 200%
// text the title sat 2 px under "Saved here".
const sheets = ['workspace', 'older', 'account', 'delete'];

for (const size of [{ name: '390', width: 390, height: 844, scale: 1 }, { name: '320 at 200%', width: 320, height: 640, scale: 2 }]) {
  for (const sheet of sheets) {
    test(`${size.name}: the ${sheet} sheet title sits 12 px under the header row`, async ({ page }) => {
      await page.setViewportSize({ width: size.width, height: size.height });
      await page.goto(`/?fake=1&seed=workspace#/more?sheet=${sheet}`);
      await expect(page.getByRole('dialog')).toBeVisible();
      if (size.scale !== 1) await page.evaluate((scale) => {
        const els = [...document.querySelectorAll<HTMLElement>('body *')];
        const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
        els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * scale}px`, 'important'); });
      }, size.scale);
      await page.waitForTimeout(300);
      const gap = await page.getByRole('dialog').evaluate((el) => {
        const title = el.querySelector('.sheet-head h2')!.getBoundingClientRect();
        const above = [...el.querySelectorAll('.sheet-row button, .sheet-row .chip, .sheet-row [role="button"]')]
          .map((node) => node.getBoundingClientRect()).filter((r) => r.height > 0);
        return Math.min(...above.map((r) => title.top - r.bottom));
      });
      expect(gap).toBeGreaterThanOrEqual(11.5);
    });
  }
}
