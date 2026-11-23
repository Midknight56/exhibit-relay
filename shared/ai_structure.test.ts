import { readFileSync } from 'node:fs';
import { expect, it } from 'vitest';

const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');

function checkRuleSources(rows: Record<string, { value: unknown; source?: string }>) {
  if (!Object.keys(rows).length) throw new Error('AI rules table is empty');
  for (const [name, row] of Object.entries(rows)) {
    if (!Object.hasOwn(row, 'value') || !row.source?.trim()) {
      throw new Error(`AI rule ${name} needs a value and source`);
    }
  }
}

it('fails on a rules row with no source and checks the actual table', () => {
  expect(() => checkRuleSources({ unsourced: { value: 60 } })).toThrow('source');
  checkRuleSources(JSON.parse(read('./rules/ai_rules.json')));
});

it('keeps the limits equal to the schema fields they cite', () => {
  const rules: Record<string, { value: number; source: string }> = JSON.parse(read('./rules/ai_rules.json'));
  for (const { value, source } of Object.values(rules)) {
    if (!source.startsWith('shared/schemas/')) continue;
    const [path, pointer] = source.slice('shared/'.length).split('#/');
    const field = pointer.split('/').reduce((schema, key) => schema[key], JSON.parse(read(`./${path}`)));
    expect(value, source).toBe(field);
  }
  const remote = JSON.parse(read('../firebase/remoteconfig.template.json'));
  expect(rules.batch_max.value).toBe(Number(remote.parameters.batch_max.defaultValue.value));
});

it('keeps bare numbers other than zero and one out of AI logic', () => {
  for (const file of ['aiChecks.ts', 'donorLines.ts', 'cloudBody.ts']) {
    const source = read(`./logic/${file}`);
    // Discard literal text and comments, while retaining code inside template expressions.
    const code = source.replace(/"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`|\/\*[\s\S]*?\*\/|\/\/[^\r\n]*/g,
      token => token.startsWith('`') ? [...token.matchAll(/\$\{([^}]*)\}/g)].map(match => match[1]).join(' ') : ' ');
    const numbers = code.match(/(?<![\w$])(?:\d[\w.]*|\.\d[\w.]*)/g) ?? [];
    expect(numbers.filter(value => value !== '0' && value !== '1'), file).toEqual([]);
  }
});

it('copies the feature prompts verbatim', () => {
  expect(read('./prompts/f2_fields.txt').trimEnd()).toBe(
    "Fill the fields from the card text. For each field copy the exact words from the text into quote. If the text does not give a field, leave it empty. Do not guess. Do not add a donor, an owner, a history or a date that is not written. Fields: number, object_name, date_received, description, location_note. Also answer donor_present: true only if a giver's name is written. Text: {transcript}",
  );
  expect(read('./prompts/f4_description.txt').trimEnd()).toBe(
    'Write one or two plain sentences that describe the object for a register. Use only these fields: {fields}. Add no fact, date, name or number.',
  );
  expect(read('./prompts/f5_pairs.txt').trimEnd()).toBe(
    'These records may describe the same object twice. List pairs that look like the same object. Quote the matching words from each. Do not decide; a person will.\n{records}',
  );
});
