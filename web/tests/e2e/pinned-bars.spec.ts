import { test, expect, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';

// A 320 x 568 phone with all text at 200%: the bars pinned to the screen (the top bar, the tabs, a task screen's next
// step) show whole, no button in them is squeezed or cut, and a third of the screen or more stays for the page.
type Route = { name: string; path: string; waitFor?: string; steps?: { click?: string; eval?: string; waitFor?: string }[] };
const cfg: { routes: Route[]; waitFor: string } = JSON.parse(readFileSync(new URL('../../../layout.routes.json', import.meta.url), 'utf8'));

test.use({ viewport: { width: 320, height: 568 } });

const largeText = (page: Page) => page.evaluate(() => {
  const els = [...document.querySelectorAll<HTMLElement>('body, body *')];
  const sizes = els.map((el) => parseFloat(getComputedStyle(el).fontSize));
  els.forEach((el, i) => { if (sizes[i]) el.style.setProperty('font-size', `${sizes[i]! * 2}px`, 'important'); });
});

const pinned = (page: Page) => page.evaluate(() => {
  const faults: string[] = [];
  const height = window.innerHeight;
  let top = 0;
  let bottom = height;
  const names: string[] = [];
  for (const bar of document.querySelectorAll<HTMLElement>('body *')) {
    const style = getComputedStyle(bar);
    if ((style.position !== 'fixed' && style.position !== 'sticky') || style.display === 'none' || style.visibility === 'hidden') continue;
    if (bar.closest('.sr-only, .skip, .scrim, [role=dialog]')) continue;
    const box = bar.getBoundingClientRect();
    if (box.width < 100 || box.height < 1 || box.bottom <= 0 || box.top >= height) continue;
    const name = bar.className || bar.tagName;
    names.push(`${name} ${Math.round(box.top)}-${Math.round(box.bottom)}`);
    if (box.top < -1 || box.bottom > height + 1) faults.push(`${name} runs off the screen (${Math.round(box.top)} to ${Math.round(box.bottom)})`);
    if (bar.scrollHeight > bar.clientHeight + 1) faults.push(`${name} hides ${bar.scrollHeight - bar.clientHeight} px of itself`);
    if (box.top <= 1) top = Math.max(top, box.bottom);
    else bottom = Math.min(bottom, box.top);
    for (const control of bar.querySelectorAll<HTMLElement>('button, a[href], [role=button]')) {
      const r = control.getBoundingClientRect();
      if (!r.width) continue;
      const label = (control.textContent ?? '').trim() || control.getAttribute('aria-label') || control.tagName;
      if (r.height < 43.5) faults.push(`"${label}" is ${Math.round(r.height)} px high`);
      if (r.top < box.top - 1 || r.bottom > box.bottom + 1 || r.left < -1 || r.right > window.innerWidth + 1) faults.push(`"${label}" sticks out of ${name}`);
      if (control.scrollHeight > control.clientHeight + 1 || control.scrollWidth > control.clientWidth + 1) faults.push(`"${label}" has cut words`);
    }
  }
  return { faults, free: Math.round(bottom - top), names };
});

for (const route of cfg.routes) {
  test(`pinned bars at 320 x 568, 200% text: ${route.name}`, async ({ page }, info) => {
    test.skip(info.project.name !== 'phone');
    await page.goto(route.path);
    await page.waitForSelector(route.waitFor ?? cfg.waitFor);
    for (const step of route.steps ?? []) {
      if (step.click) await page.locator(step.click).first().click();
      else if (step.eval) await page.evaluate(step.eval);
      else if (step.waitFor) await page.waitForSelector(step.waitFor);
    }
    // The top bar gets its Back button just after the screen shows: wait, so every text is scaled.
    await page.waitForTimeout(500);
    await largeText(page);
    await page.waitForTimeout(300);
    const seen = await pinned(page);
    await page.screenshot({ path: `${process.env.SHOT_DIR ?? 'test-results/pinned'}/${route.name.replace(/\W+/g, '-')}.png` });
    expect(seen.faults, seen.names.join('; ')).toEqual([]);
    expect(seen.free, `room for the page: ${seen.names.join('; ')}`).toBeGreaterThanOrEqual(Math.floor(568 / 3));
  });
}
