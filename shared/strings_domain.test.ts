import { readFileSync } from 'node:fs';
import { expect, it } from 'vitest';
import type { checkF4 } from './logic/aiChecks';
import type { CsvColumns, importCsv } from './logic/csv';
import type { moveObject, movePlace } from './logic/places';
import type { UnknownKind } from './logic/records';
import domainEvents from './tables/events.domain.json';
import domainStrings from './tables/strings.domain.en.json';
import shellStrings from './tables/strings.en.json';

const words: Record<string, string> = domainStrings;
const slotsByKey: Record<string, readonly string[]> = {
  'workspace.tile_count': ['{count}'],
  'capture.read_count': ['{count}'],
  'capture.photo_check_digits': ['{words}'],
  'object.number_tag': ['{number}'],
  'duplicates.number_pair': ['{left}', '{right}'],
  'import.row': ['{row}'],
  'import.ready_count': ['{count}'],
  'import.bad_count': ['{count}'],
};

type Reason = Extract<ReturnType<typeof checkF4 | typeof moveObject | typeof movePlace>, { reason: string }>['reason']
  | ReturnType<typeof importCsv>['bad'][number]['reason'];
const reasonCodes = {
  invalid_answer: true,
  new_number: true,
  new_date: true,
  new_name: true,
  unknown_place: true,
  place_loop: true,
  revision_limit: true,
  invalid_label: true,
  missing_number: true,
  number_too_long: true,
  name_missing: true,
  name_too_long: true,
  description_too_long: true,
  duplicate_in_file: true,
  malformed_csv: true,
  row_limit: true,
} satisfies Record<Reason, true>;

it('keeps domain copy separate and uses plain words with supported slots', () => {
  const dash = /[\u2012-\u2015\u2e3a\u2e3b]|\p{L}\s*\p{Pd}\s*\p{L}/u;
  const toolName = /\b(?:AI|Gemini|Nano Banana|AICore|Prompt API|Foundation Models|Apple Intelligence|Firebase|Vertex AI|ML Kit)\b/iu;

  for (const [key, value] of Object.entries(words)) {
    expect(key.trim()).not.toBe('');
    expect(value.trim(), key).not.toBe('');
    expect(Object.hasOwn(shellStrings, key), key).toBe(false);
    const slots = value.match(/\{\w+\}/g) ?? [];
    expect(slots, key).toEqual(slotsByKey[key] ?? []);
    const prose = value.replace(/\{\w+\}/g, '');
    expect(prose, key).not.toMatch(/[{}\p{N}]/u);
    expect(prose, key).not.toMatch(dash);
    expect(prose, key).not.toMatch(toolName);
  }
  for (const key of Object.keys(slotsByKey)) expect(words).toHaveProperty([key]);
});

it('names every screen, tile, unknown, duplicate action, import column and feature', () => {
  const unknowns = { no_card: true, no_date: true, no_place: true, no_donor_line: true } satisfies Record<UnknownKind, true>;
  const columns = { number: true, name: true, description: true, place: true } satisfies Record<keyof CsvColumns, true>;
  for (const key of [
    ...['register_setup', 'workspace', 'capture', 'card_review', 'object', 'source', 'duplicates', 'locations', 'unknowns',
      'register', 'import', 'history'].map(screen => `${screen}.title`),
    ...['cards_waiting', 'records_in_review', 'duplicates_to_check', 'unknowns'].map(tile => `workspace.${tile}`),
    ...Object.keys(unknowns).map(kind => `unknown.kind.${kind}`),
    ...['keep', 'merge', 'renumber'].map(action => `duplicates.${action}`),
    ...Object.keys(columns).map(column => `csv.column.${column}`),
    ...['f1_card_text', 'f2_fields', 'f4_description', 'f5_pairs'].map(feature => `up.feature_${feature}`),
  ]) expect(words).toHaveProperty([key]);
});

it('explains every check refusal', () => {
  // F1, F2, F5 and checkField signal refusal with a null, blank or empty result.
  for (const code of [...Object.keys(reasonCodes), 'picture_refused', 'fields_refused', 'value_refused', 'pairs_refused']) {
    expect(words).toHaveProperty([`reason.${code}`]);
  }
});

it('lists every domain event and its allowed values in the privacy event list', () => {
  const privacy = readFileSync(new URL('../PRIVACY.md', import.meta.url), 'utf8');
  expect(Object.keys(domainEvents)).toEqual(expect.arrayContaining([
    'setup_save', 'card_add', 'card_read', 'field_approve', 'donor_line_mark', 'object_approve',
    'description_draft', 'duplicate_action', 'place_add', 'move', 'csv_import', 'export', 'history_open',
    'copy_save', 'copy_open',
  ]));
  for (const [name, params] of Object.entries<Record<string, string[]>>(domainEvents)) {
    const values = Object.entries(params).map(([key, allowed]) => `${key} (${allowed.join(', ')})`);
    const bullet = `- \`${name}\` ${values.length ? `carries ${values.join(', ')}` : 'has no values'}.`;
    expect(privacy.split(/\r?\n/), name).toContain(bullet);
  }
});
