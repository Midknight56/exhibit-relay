import { expect, it } from 'vitest';
import cases from '../fixtures/logic/csv_cases.json';
import records from '../fixtures/logic/domain_records.json';
import { exportCsv, importCsv } from './csv';
import rules from '../rules/register_rules.json';

it('maps columns and reports exactly the three bad rows at their physical lines', () => {
  const { csv, columns, good, bad } = cases.mapped;
  expect(importCsv(csv, columns, [records.places])).toEqual({ good, bad });
});

it('exports a fixed header and preserves quotes, commas and line breaks', () => {
  const { columns, good, csv } = cases.escaped;
  const objects = good.map((row) => ({ ...records.objects, ...row }));
  expect(exportCsv(objects, [records.places])).toBe(csv.replace(records.places.id, records.places.label));
  expect(importCsv(csv, columns, [records.places])).toEqual({ good, bad: [] });
});

it('exports the readable place and leaves a missing place blank', () => {
  const place = records.places;
  const row = { ...records.objects, place_id: place.id };
  expect(exportCsv([row, { ...row, place_id: 'missing-place' }], [place])).toBe(
    'number,name,description,place\r\n1987.12.3,Brass ship lantern,,Shelf B2\r\n1987.12.3,Brass ship lantern,,\r\n',
  );
});

it('shows malformed, missing and overlong fields by line', () => {
  const { columns, csv, bad } = cases.invalid;
  expect(importCsv(csv, columns, [])).toEqual({ good: [], bad });
});

it('reports every row beyond the import limit', () => {
  const columns = cases.escaped.columns;
  const limit = rules.csv_rows_max.value;
  const rows = Array.from({ length: limit + 2 }, (_, i) => `2026.7.${i},Object,,`);
  const result = importCsv(['number,name,description,place', ...rows].join('\n'), columns, []);
  expect(result.good).toHaveLength(limit);
  expect(result.bad).toEqual([
    { line: limit + 2, reason: 'row_limit' },
    { line: limit + 3, reason: 'row_limit' },
  ]);
});