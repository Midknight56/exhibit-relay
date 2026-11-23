import { readFileSync } from 'node:fs';
import { expect, it } from 'vitest';
import rules from '../rules/register_rules.json';

const logic = ['records', 'numbers', 'duplicates', 'unknowns', 'cardValues', 'places', 'history', 'csv', 'roundTrip', 'tiles'];
const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');

function checkSources(rows: Record<string, { value: number; source?: string }>) {
  for (const [key, row] of Object.entries(rows)) {
    if (!row.source?.trim()) throw new Error(`Missing source for ${key}`);
  }
}

// Skip comments, quoted strings and regular expression bodies. Keep template substitutions in the scan.
const lexemes = /\/\*[\s\S]*?\*\/|\/\/[^\r\n]*|"(?:\\[\s\S]|[^"\\])*"|'(?:\\[\s\S]|[^'\\])*'|`(?:\\[\s\S]|[^`\\$]|\$(?!\{))*|`|\/(?![\s*/])(?:\\.|\[(?:\\.|[^\]\\])*\]|[^/\[\\\r\n])+\/[dgimsuvy]*(?![\w$])|(?:\d[\w.]*(?:[eE][+-]\d[\d_]*)?|\.\d[\w.]*)|[\w$]+/g;

function bareNumbers(source: string): string[] {
  return [...source.matchAll(lexemes)].map(([token]) => token)
    .filter((token) => /^\.?\d/.test(token) && token !== '0' && token !== '1');
}

it('fails a rules row with a missing or blank source', () => {
  expect(() => checkSources({ cap: { value: 3 } })).toThrow('Missing source for cap');
  expect(() => checkSources({ cap: { value: 3, source: ' ' } })).toThrow('Missing source for cap');
  expect(Object.keys(rules).length).toBeGreaterThan(0);
  expect(() => checkSources(rules)).not.toThrow();
});

it('matches each schema quote and the CSV row cap citation', () => {
  for (const [key, { value, source }] of Object.entries(rules)) {
    if (key === 'csv_rows_max') {
      expect(source).toContain('SPEC-EXHIBIT-RELAY.md section 3 (S12)');
      expect(source).toContain(`How the CSV import (S12) writes ${value} rows`);
      continue;
    }
    const match = /^(\S+\.json) (\S+): "([^"]+)": (\d+)$/.exec(source);
    expect(match, key).not.toBeNull();
    const [, file, path, field, quoted] = match!;
    const schema = JSON.parse(read(`../schemas/${file}`));
    const node = path.split('.').reduce((property, part) => property[part], schema);
    expect(node[field], source).toBe(value);
    expect(Number(quoted), source).toBe(value);
  }
});

it('catches bare numeric literals and allows regular expression and comment syntax', () => {
  expect(bareNumbers("/* 60 */ const step2 = '60'; // 200\n x = 0x3c + .5 + 1 + 0;")).toEqual(['0x3c', '.5']);
  expect(bareNumbers('const key = `row-${2}`; const pattern = /[0-9]{4}/;')).toEqual(['2']);
});

it.each(logic)('%s has no bare numeric limit', (name) => {
  expect(bareNumbers(read(`./${name}.ts`))).toEqual([]);
});