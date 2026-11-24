/// <reference types="node" />
// The 24 Nov 2026 redesign colours (design_handoff_app_suite/exhibit-relay/exhibit-relay-tokens.json), light and dark,
// as theme roles in shared/tables/theme.json. Every platform reads that file, so this pins it for web, Android and iPhone.
import { readFileSync } from 'node:fs';
import { expect, it } from 'vitest';

const theme = JSON.parse(readFileSync(new URL('../../../shared/tables/theme.json', import.meta.url), 'utf8'));
const palette = theme.palettes[theme.default];

// role: [light, dark]
const design: Record<string, [string, string]> = {
  background: ['#E9EEF3', '#191816'],
  surface: ['#FAFCFE', '#211F1B'],
  raised: ['#F0F4F8', '#2C2821'],
  text: ['#1B2A41', '#F7EFE2'],
  second_text: ['#465972', '#CEC2AE'],
  line: ['#596C82', '#8F8573'],
  hair: ['#C4CFDB', '#3A352C'],
  main: ['#1B2A41', '#DCB471'],
  main_text: ['#FAFCFE', '#191816'],
  tag_paper: ['#F1E6CC', '#E6D9B8'],
  tag_ink: ['#1B2A41', '#1B2A41'],
  tag_device: ['#CFE6D6', '#CFE6D6'],
  duplicate: ['#8C1C13', '#E87C6A'],
  approved: ['#2E785B', '#90C9A3'],
  device: ['#E9F6EF', '#25392D'],
  device_text: ['#2E785B', '#BCDFC7'],
  cloud: ['#DCE8F5', '#283542'],
  cloud_text: ['#1B2A41', '#CBDDEB'],
  wait: ['#F4E9D1', '#3C3222'],
  wait_text: ['#62451C', '#F4DDAA'],
};

function luminance(hex: string) {
  const [r, g, b] = hex.slice(1).match(/../g)!.map((part) => {
    const c = parseInt(part, 16) / 255;
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!;
}
const contrast = (a: string, b: string) => {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi! + 0.05) / (lo! + 0.05);
};

it('the default palette holds every redesign colour, light and dark', () => {
  expect(palette.dark, 'a dark set').toBeTruthy();
  for (const [role, [light, dark]] of Object.entries(design)) {
    expect(palette.light[role], `light ${role}`).toBe(light);
    expect(palette.dark[role], `dark ${role}`).toBe(dark);
  }
});

it('the new text pairs meet 4.5 to 1 in both modes', () => {
  const pairs: Array<[string, string]> = [
    ['tag_ink', 'tag_paper'], ['tag_ink', 'tag_device'],
    ['duplicate', 'background'], ['duplicate', 'surface'],
    ['approved', 'background'], ['approved', 'surface'],
  ];
  for (const mode of ['light', 'dark'] as const) {
    for (const [fg, bg] of pairs) {
      const ratio = contrast(palette[mode][fg], palette[mode][bg]);
      expect(ratio, `${mode} ${fg} on ${bg} is ${ratio.toFixed(2)}`).toBeGreaterThanOrEqual(4.5);
    }
  }
});

// The lead's 24 Nov 2026 look: the Approved chip's dot was almost invisible (device green on the pale chip fill).
// A status dot is a graphic, so it needs 3 to 1 against the chip fill (raised), light and dark.
it('the Approved chip dot uses the approved colour, at 3 to 1 on the chip fill', () => {
  const css = readFileSync(new URL('../../src/ui/er.css', import.meta.url), 'utf8');
  expect(css).toMatch(/\.status-pill\.ok \.dot \{ background: var\(--approved/);
  for (const mode of ['light', 'dark'] as const) {
    const ratio = contrast(palette[mode].approved, palette[mode].raised);
    expect(ratio, `${mode} approved on raised is ${ratio.toFixed(2)}`).toBeGreaterThanOrEqual(3);
  }
});
