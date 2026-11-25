import { expect, test, type Locator, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';

// A 320 x 568 phone with all text at 200% and the keyboard open (260 px, as the reach check: 308 left). On every screen
// and sheet with a text field, each field with focus shows with nothing on top of it, and each main or delete button can be
// brought into view, uncovered.
const KEYBOARD = 260;
type Route = { name: string; path: string; waitFor?: string; steps?: { click?: string; eval?: string; waitFor?: string }[] };
const cfg: { routes: Route[]; waitFor: string } = JSON.parse(readFileSync(new URL('../../../layout.routes.json', import.meta.url), 'utf8'));
const sheets: Route[] = ['workspace', 'account', 'delete', 'copy', 'restore', 'older']
  .map((name) => ({ name: `sheet ${name}`, path: `/?fake=1&seed=workspace#/more?sheet=${name}` }));
sheets.push({ name: 'sheet delete, typed word', path: '/?fake=1&seed=workspace#/more?sheet=delete',
  steps: [{ click: '[role=dialog] button:has-text("Next")' }, { waitFor: '#del-type' }] });
/** The screens that have a text field (the others have lists to pick from, no keyboard): finding none is a walk fault. */
const withFields = ['Setup', 'Capture', 'Review', 'Duplicates', 'Locations', 'Register', 'Records in review', 'sheet workspace', 'sheet delete, typed word'];
const TYPED = ':is(textarea, input:not([type=checkbox], [type=radio], [type=file], [type=hidden], [type=date], [type=range])):not([readonly], [disabled]):visible';

const bigText = (page: Page) => page.evaluate(() => {
  const els = [...document.querySelectorAll<HTMLElement>('body *')];
  const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
  els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * 2}px`, 'important'); });
});

/** What covers the part of an element that is on the screen: a point near each edge of it must give the element. */
const seen = (el: Locator) => el.evaluate((node) => {
  const r = node.getBoundingClientRect();
  const x = Math.min(innerWidth - 2, Math.max(1, r.left + r.width / 2));
  const top = Math.max(r.top, 0), bottom = Math.min(r.bottom, innerHeight);
  const covered = bottom - top < Math.min(r.height, 44) - 0.5 ? [`only ${Math.round(bottom - top)} px of it on the screen`]
    : [top + 4, (top + bottom) / 2, bottom - 4].flatMap((y) => {
      const hit = document.elementFromPoint(x, y);
      return hit && (node === hit || node.contains(hit)) ? [] : [`${Math.round(y)}: ${hit ? hit.className || hit.tagName : 'nothing'}`];
    });
  return { top: Math.round(r.top), bottom: Math.round(r.bottom), screen: innerHeight, covered };
});

const slug = (s: string) => s.replace(/\W+/g, '-');

for (const route of [...cfg.routes, ...sheets]) {
  test(`keyboard open at 320 x 568, 200% text: ${route.name}`, async ({ page }, info) => {
    test.skip(info.project.name !== 'phone');
    await page.setViewportSize({ width: 320, height: 568 });
    await page.goto(route.path);
    await page.waitForSelector(route.waitFor ?? cfg.waitFor);
    for (const step of route.steps ?? []) {
      if (step.click) await page.locator(step.click).first().click();
      else if (step.eval) await page.evaluate(step.eval);
      else if (step.waitFor) await page.waitForSelector(step.waitFor);
    }
    await page.waitForTimeout(500);
    const area = (await page.locator('[role=dialog]:visible').count()) ? page.locator('[role=dialog]:visible').last() : page.locator('main');
    const fields = area.locator(TYPED);
    const count = await fields.count();
    if (withFields.includes(route.name)) expect(count, 'text fields found').toBeGreaterThan(0);
    test.skip(count === 0, 'no text field');
    await bigText(page);
    await page.waitForTimeout(300);
    const faults: string[] = [];
    for (let i = 0; i < count; i++) {
      const field = fields.nth(i);
      await page.setViewportSize({ width: 320, height: 568 });
      await field.focus();
      await page.setViewportSize({ width: 320, height: 568 - KEYBOARD });
      await page.waitForTimeout(250);
      // The browser brings the field with focus into view, no further than it must.
      await field.evaluate((el) => el.scrollIntoView({ block: 'nearest' }));
      await page.waitForTimeout(250);
      const label = await field.evaluate((el) => (el as HTMLInputElement).labels?.[0]?.textContent?.trim().slice(0, 40) || el.id || el.tagName);
      const f = await seen(field);
      if (f.covered.length) faults.push(`field "${label}" ${f.top} to ${f.bottom} of ${f.screen}: ${f.covered.join(', ')}`);
      if (i === 0) await page.screenshot({ path: `${process.env.SHOT_DIR ?? 'test-results/keyboard'}/${slug(route.name)}.png` });
    }
    const buttons = area.locator('.btn.main:visible, .btn.danger:visible');
    const mains = await buttons.count();
    for (let i = 0; i < mains; i++) {
      const button = buttons.nth(i);
      await button.evaluate((el) => el.scrollIntoView({ block: 'nearest' }));
      await page.waitForTimeout(200);
      const b = await seen(button);
      if (b.covered.length) faults.push(`button "${(await button.textContent())?.trim()}" ${b.top} to ${b.bottom} of ${b.screen}: ${b.covered.join(', ')}`);
      if (i === mains - 1) await page.screenshot({ path: `${process.env.SHOT_DIR ?? 'test-results/keyboard'}/${slug(route.name)}-button.png` });
    }
    console.log(`KB ${route.name}: ${count} fields, ${mains} main or delete buttons`);
    expect(faults).toEqual([]);
  });
}
