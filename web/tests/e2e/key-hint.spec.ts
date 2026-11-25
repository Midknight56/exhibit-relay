import { expect, test } from '@playwright/test';

// The Review card's keyboard hint ("Tab moves ... Enter approves ...") shows where a keyboard is likely (a mouse or
// pad that can hover and point finely), and not on a touch phone.
test('the keyboard hint shows with a mouse and not on a touch phone', async ({ page }, info) => {
  await page.goto('/?fake=1&seed=workspace&device=available#/home');
  await page.waitForSelector('[data-screen="S3"]');
  await page.evaluate(async () => {
    const shell = (window as unknown as { __shell: any }).__shell;
    const saved = await shell.repo.saveCard({ transcript: ['2026.14.3', 'Brass ship compass'].join('\n'), side: 'typed' });
    location.hash = '#/review/' + saved.id;
  });
  await expect(page.getByRole('button', { name: 'Find fields in card text', exact: true })).toBeVisible();
  const hint = page.getByText('Tab moves to the next control.', { exact: false });
  if (info.project.name === 'phone') await expect(hint).toBeHidden();
  else await expect(hint).toBeVisible();
});
