import { expect, test, type Page } from '@playwright/test';
import { ER_ROLES, home, setup, theme } from './er-seed';

// His point (24 Nov 2026): the number on a tag ran left into the ring and dot instead of lining up. On every screen with
// a tag: the ring starts at or after the content edge, the ring, dot and number do not overlap, the number is centred on
// the ring, and a name under a tag starts where the number starts (within 2 px).

/** Faults on the screen's tags, and how many tags were measured. */
function tagFaults(page: Page) {
  return page.evaluate(() => {
    const faults: string[] = [];
    const textLeft = (el: Element) => {
      const range = document.createRange();
      range.selectNodeContents(el);
      return [...range.getClientRects()].find((r) => r.width > 0)?.left ?? el.getBoundingClientRect().left;
    };
    const tags = [...document.querySelectorAll('.record-tag')].filter((tag) => tag.getClientRects().length);
    for (const tag of tags) {
      const ring = tag.querySelector('.record-tag-ring');
      const dot = tag.querySelector('.record-tag-dot');
      const num = tag.querySelector('.record-tag-num');
      if (!ring || !dot || !num) { faults.push(`${tag.textContent}: no ring, dot or number`); continue; }
      const label = num.textContent;
      let box = tag.parentElement;
      while (box && box !== document.body && parseFloat(getComputedStyle(box).paddingLeft) === 0) box = box.parentElement;
      const style = getComputedStyle(box!);
      const edge = box!.getBoundingClientRect().left + parseFloat(style.borderLeftWidth) + parseFloat(style.paddingLeft);
      const r = ring.getBoundingClientRect();
      const d = dot.getBoundingClientRect();
      const n = num.getBoundingClientRect();
      const nx = textLeft(num);
      if (r.left < edge - 0.5) faults.push(`${label}: ring ${(edge - r.left).toFixed(1)} px past the content edge`);
      if (d.left < r.right) faults.push(`${label}: dot overlaps the ring by ${(r.right - d.left).toFixed(1)} px`);
      if (nx < d.right) faults.push(`${label}: number overlaps the dot by ${(d.right - nx).toFixed(1)} px`);
      const off = Math.abs((n.top + n.bottom) / 2 - (r.top + r.bottom) / 2);
      if (off > 2) faults.push(`${label}: number ${off.toFixed(1)} px off the ring's centre line`);
      // The paper, the dot and the ring must be drawn (a colour that is not set paints nothing).
      const paper = tag.querySelector('.record-tag-paper')!;
      const clear = (c: string) => c === 'rgba(0, 0, 0, 0)' || c === 'transparent';
      if (clear(getComputedStyle(paper).backgroundColor)) faults.push(`${label}: no paper colour`);
      if (clear(getComputedStyle(dot).backgroundColor)) faults.push(`${label}: no dot colour`);
      const ringStyle = getComputedStyle(ring);
      if (parseFloat(ringStyle.borderLeftWidth) < 1 || clear(ringStyle.borderLeftColor)) faults.push(`${label}: no ring line`);
      const name = tag.closest('.tagged, .ledger-row')?.querySelector('.record-tag-name');
      if (name) {
        const gap = textLeft(name) - nx;
        if (Math.abs(gap) > 2) faults.push(`${label}: name starts ${gap.toFixed(1)} px from the number`);
      }
    }
    return { count: tags.length, faults };
  });
}

async function check(page: Page, screen: string, minimum = 1) {
  await expect(page.locator(`[data-screen="${screen}"] .record-tag`).first()).toBeVisible();
  const { count, faults } = await tagFaults(page);
  expect(count, `${screen}: tags measured`).toBeGreaterThanOrEqual(minimum);
  expect(faults, screen).toEqual([]);
}

for (const scheme of ['light', 'dark'] as const) test(`${scheme}: every tag is drawn, starts at the content edge and its number lines up with the name`, async ({ page }) => {
  await page.emulateMedia({ colorScheme: scheme });
  await setup(page);
  // The tag colours on the page are the theme file's (virtual:er-colours.css), in this mode.
  const set = theme.palettes[theme.default][scheme] as Record<string, string>;
  const onPage = await page.evaluate((names) => names.map((n) => getComputedStyle(document.documentElement)
    .getPropertyValue(`--${n.replace('_', '-')}`).trim().toUpperCase()), ER_ROLES);
  expect(onPage).toEqual(ER_ROLES.map((role) => set[role]!.toUpperCase()));
  await home(page).getByRole('button', { name: /Duplicates to check/ }).click();
  await check(page, 'S8', 2);

  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  await home(page).getByRole('button', { name: /Unknowns/ }).click();
  await check(page, 'S10');

  await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
  await home(page).getByRole('button', { name: 'Register', exact: true }).click();
  await check(page, 'S11', 6);

  await page.locator('[data-screen="S11"] .record-tag').first().click();
  await check(page, 'S6');
  await page.locator('[data-screen="S6"]').getByRole('button', { name: 'View sources' }).click();
  await check(page, 'S7');
});
