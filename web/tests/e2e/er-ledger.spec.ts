import { expect, test, type Page } from '@playwright/test';
import { home, review, setup } from './er-seed';

// The 24 Nov 2026 redesign's Exhibit Relay parts, measured on the real screens, light and dark:
// the card text as a ruled index card with the donor line tinted and locked; the register as one ruled card with the
// tag and its status on one line; and the duplicate tags hung on one string through their rings.

const CARD = '2026.14.3\nBrass ship compass\nReceived 20 November 2026\nGiven by Ada Moreau\nShelf B2';
const DONOR = 'Given by Ada Moreau';

async function typeCard(page: Page) {
  await page.goto('/?fake=1&device=available#/setup');
  await page.getByLabel('Workspace name').fill('Harbour museum');
  await page.getByRole('button', { name: 'Start', exact: true }).click();
  await home(page).getByRole('button', { name: 'Add cards', exact: true }).click();
  const capture = page.locator('[data-screen="S4"]');
  await capture.getByRole('button', { name: 'Type', exact: true }).click();
  await capture.getByLabel('Card text').fill(CARD);
  await capture.getByRole('button', { name: 'Save card' }).click();
  await expect(review(page)).toBeVisible();
}

for (const scheme of ['light', 'dark'] as const) {
  test(`${scheme}: the card text is a ruled index card and the donor line is tinted with a lock`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await typeCard(page);
    await review(page).getByRole('button', { name: 'Mark the donor line' }).click();
    await page.getByRole('checkbox', { name: DONOR, exact: true }).click();
    await expect(page.getByRole('checkbox', { name: DONOR, exact: true })).toBeChecked();
    const card = review(page).locator('.index-card');
    await expect(card.locator('.index-line')).toHaveCount(5);
    const faults = await card.evaluate((el, donor) => {
      const out: string[] = [];
      const bg = (e: Element) => getComputedStyle(e).backgroundColor;
      const lines = [...el.querySelectorAll('.index-line')];
      lines.forEach((line, i) => {
        const isDonor = line.textContent!.trim() === donor;
        if (isDonor !== line.hasAttribute('data-donor')) out.push(`line ${i + 1}: donor mark is ${line.hasAttribute('data-donor')}`);
        const lock = line.querySelector('.lock-mark');
        if (isDonor && (!lock || lock.getBoundingClientRect().width < 4)) out.push(`line ${i + 1}: no lock`);
        if (isDonor && bg(line) === bg(el)) out.push(`line ${i + 1}: no tint`);
        if (!isDonor && lock) out.push(`line ${i + 1}: a lock on a line that is not the donor line`);
        const rule = parseFloat(getComputedStyle(line).borderBottomWidth);
        if (i < lines.length - 1 && rule < 1) out.push(`line ${i + 1}: no rule under it`);
      });
      if (bg(el) === 'rgba(0, 0, 0, 0)') out.push('the card has no paper colour');
      return out;
    }, DONOR);
    expect(faults).toEqual([]);
  });

  test(`${scheme}: the register is one ruled card, tag and status on one line; duplicates hang on one string`, async ({ page }, info) => {
    await page.emulateMedia({ colorScheme: scheme });
    await setup(page);

    await home(page).getByRole('button', { name: /Duplicates to check/ }).click();
    const strung = page.locator('[data-screen="S8"] .strung').first();
    await expect(strung).toBeVisible();
    const stringFaults = await strung.evaluate((ul) => {
      const out: string[] = [];
      const items = [...ul.querySelectorAll(':scope > .strung-item')];
      if (items.length < 2) return [`${items.length} tags on the string`];
      const rings = items.map((li) => li.querySelector('.record-tag-ring')!.getBoundingClientRect());
      const pieces = items.map((li) => li.querySelector('.string-piece')!.getBoundingClientRect());
      const mid = (r: DOMRect) => (r.top + r.bottom) / 2;
      if (Math.abs(pieces[0]!.top - mid(rings[0]!)) > 1.5) out.push(`string starts ${(pieces[0]!.top - mid(rings[0]!)).toFixed(1)} px from the first ring's centre`);
      const last = items.length - 1;
      if (Math.abs(pieces[last]!.bottom - mid(rings[last]!)) > 1.5) out.push(`string ends ${(pieces[last]!.bottom - mid(rings[last]!)).toFixed(1)} px from the last ring's centre`);
      for (let i = 0; i < last; i++) {
        if (Math.abs(pieces[i]!.bottom - pieces[i + 1]!.top) > 1) out.push(`a gap of ${(pieces[i + 1]!.top - pieces[i]!.bottom).toFixed(1)} px in the string after tag ${i + 1}`);
      }
      items.forEach((_, i) => {
        const x = (pieces[i]!.left + pieces[i]!.right) / 2;
        const rx = (rings[i]!.left + rings[i]!.right) / 2;
        if (Math.abs(x - rx) > 1) out.push(`string misses ring ${i + 1} by ${(x - rx).toFixed(1)} px`);
        if (pieces[i]!.width < 1) out.push(`string piece ${i + 1} is not drawn`);
      });
      return out;
    });
    expect(stringFaults).toEqual([]);

    // The phone shows the ledger list; the desktop shows the register table.
    test.skip(info.project.name !== 'phone', 'the ledger list is the phone layout');
    await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
    await home(page).getByRole('button', { name: 'Register', exact: true }).click();
    const ledger = page.locator('[data-screen="S11"] .ledger');
    await expect(ledger).toBeVisible();
    const ledgerFaults = await ledger.evaluate((ul) => {
      const out: string[] = [];
      const items = [...ul.querySelectorAll(':scope > .ledger-item')];
      if (items.length < 6) out.push(`${items.length} rows in the ledger`);
      items.forEach((li, i) => {
        const r = li.getBoundingClientRect();
        if (i > 0) {
          const prev = items[i - 1]!.getBoundingClientRect();
          if (Math.abs(r.top - prev.bottom) > 1) out.push(`row ${i + 1} is ${(r.top - prev.bottom).toFixed(1)} px from the row above (rows touch)`);
          if (parseFloat(getComputedStyle(li).borderTopWidth) < 1) out.push(`row ${i + 1}: no hairline above it`);
        }
        const tag = li.querySelector('.record-tag')!.getBoundingClientRect();
        const pill = li.querySelector('.status-pill')!.getBoundingClientRect();
        const mid = (b: DOMRect) => (b.top + b.bottom) / 2;
        if (Math.abs(mid(tag) - mid(pill)) > 2) out.push(`row ${i + 1}: status ${(mid(pill) - mid(tag)).toFixed(1)} px off the tag's centre line`);
        if (pill.left < tag.right) out.push(`row ${i + 1}: status not beside the tag`);
        if (pill.right > r.right + 0.5) out.push(`row ${i + 1}: status runs out of the row`);
      });
      return out;
    });
    expect(ledgerFaults).toEqual([]);
  });
}

// The register's file actions are list rows in one card each (the kit's ListCard and ListRow), not a grid of buttons.
// A save in progress turns its rows off: still buttons, disabled, drawn with a dashed edge (never a fade alone).
for (const scheme of ['light', 'dark'] as const) {
  test(`${scheme}: the register's file actions are rows in a list card`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await setup(page);
    await home(page).getByRole('button', { name: 'Register', exact: true }).click();
    const screen = page.locator('[data-screen="S11"]');
    // Import, Locations and History are the board's three buttons above Filter (er-board-3.spec.ts); the rest are rows.
    for (const name of ['Import', 'Locations', 'History']) {
      const button = screen.getByRole('button', { name, exact: true });
      await expect(button, name).not.toHaveClass(/list-row/);
      expect((await button.boundingBox())!.height, name).toBeGreaterThanOrEqual(44);
    }
    const names = ['Export CSV', 'Export JSON', 'Export PDF', 'Save a copy', 'Open a copy'];
    for (const name of names) {
      const button = screen.getByRole('button', { name, exact: true });
      await expect(button, name).toHaveClass(/list-row/);
      await expect(button.locator('xpath=ancestor::*[contains(@class,"list-card")]'), name).toHaveCount(1);
    }
    const faults = await screen.evaluate((el) => {
      const out: string[] = [];
      const width = document.documentElement.clientWidth;
      for (const card of el.querySelectorAll('.register-controls .list-card')) {
        const r = card.getBoundingClientRect();
        if (r.left < 16 - 0.5 || width - r.right < 16 - 0.5) out.push(`card ${r.left}..${r.right} not 16 px in`);
      }
      for (const row of el.querySelectorAll('.register-controls .list-row')) {
        const r = row.getBoundingClientRect();
        if (r.height < 44) out.push(`${row.textContent}: ${r.height} px tall`);
      }
      return out;
    });
    expect(faults).toEqual([]);
    const off = await screen.getByRole('button', { name: 'Export CSV', exact: true }).evaluate((b) => {
      b.setAttribute('disabled', '');
      const s = getComputedStyle(b);
      return { outline: s.outlineStyle, border: s.borderStyle };
    });
    expect([off.outline, off.border]).toContain('dashed');
  });
}
