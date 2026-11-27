import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { checkDeviceCardFields, checkF1, checkF2, checkF4, checkF5, type ApprovedFields, type BatchRecord } from './aiChecks';

const blank = { value: '', quote: '' };
const emptyFields = {
  number: blank,
  object_name: blank,
  date_received: blank,
  description: blank,
  location_note: blank,
};
const fields = {
  number: '1987.4.8',
  object_name: 'Rim dish',
  date_received: '4 June 1987',
  description: 'Glazed rim with 2 chips',
  location_note: 'Shelf 6',
};
const records = [
  { id: 'dish-a', number: '1987.4.8', name: 'Rim dish', description: 'Glazed rim with 2 chips' },
  { id: 'dish-b', number: '1987.4.9', name: 'Clay dish', description: 'Glazed rim with a notch' },
];
const pair = { a: 'dish-a', b: 'dish-b', quote_a: 'Rim dish', quote_b: 'Clay dish', why: 'Both are dishes.' };

function readCases<T>(file: string): T[] {
  return JSON.parse(readFileSync(new URL(`../fixtures/ai/${file}.json`, import.meta.url), 'utf8')).cases;
}

describe('F1 card text', () => {
  it('checks the 12 card text answers', () => {
    const cases = readCases<{ name: string; answer: unknown; expected: unknown }>('f1_texts');
    expect(cases).toHaveLength(12);
    for (const { name, answer, expected } of cases) expect(checkF1(answer), name).toEqual(expected);
  });
});

describe('F2 card fields', () => {
  const transcript = 'No. 1987.4.8\nRim dish\n4 June 1987';
  const number = { value: '1987.4.8', quote: 'No. 1987.4.8' };

  it('blanks a quote missing from the transcript and keeps another valid field', () => {
    const answer = { ...emptyFields, number, object_name: { value: 'Clay dish', quote: 'Clay dish' }, donor_present: false };
    expect(checkF2(answer, transcript)).toEqual({ ...emptyFields, number, donor_present: false });
  });

  it('blanks a value that differs from its quote', () => {
    const answer = { ...emptyFields, number: { ...number, value: '1987.4.9' }, donor_present: false };
    expect(checkF2(answer, transcript)).toEqual({ ...emptyFields, donor_present: false });
  });

  it('keeps a description across runs of spaces, tabs and line breaks', () => {
    const description = { value: 'handle  cracked', quote: 'handle\t cracked' };
    const { checked, refused } = checkDeviceCardFields({ description }, 'Note: handle\n\tcracked', []);
    expect(checked.description).toEqual({ value: 'handle cracked', quote: description.quote });
    expect(refused).toEqual([]);
  });

  it.each(['2024.12.07', '2024-12-07'])('accepts %s for a written year-first dotted date', value => {
    const date_received = { value, quote: '2024.12.07' };
    const { checked, refused } = checkDeviceCardFields({ date_received }, 'Receipt 2024.12.07', []);
    expect(checked.date_received).toEqual(date_received);
    expect(refused).toEqual([]);
  });

  it.each(['2023.02.29', '07.12.2024', '07/12/2024'])('blanks the device date %s', value => {
    const { checked, refused } = checkDeviceCardFields({ date_received: { value, quote: value } }, `Receipt ${value}`, []);
    expect(checked.date_received).toEqual(blank);
    expect(refused).toEqual(['date_received']);
  });

  it.each([
    ['XY/4 is not an accession number', 'XY/4'],
    ['Accession: XY/4 / crossed out', 'XY/4'],
    ['Received: 12 .. ?', '12 .. ?'],
    ['Accession: Rn/1|I', 'Rn/1'],
  ])('leaves the accession blank on %s', (source, value) => {
    expect(checkF2({ number: { value, quote: value } }, source).number).toEqual(blank);
  });

  it('keeps a full accession on a card that also lists a packing slip', () => {
    const code = { value: 'Rn/1|I', quote: 'Rn/1|I' };
    expect(checkF2({ number: code }, 'Packing slip 88/4; Accession: Rn/1|I').number).toEqual(code);
  });

  it('checks the 30 card transcripts and model answers', () => {
    const cases = readCases<{ name: string; transcript: string; answer: unknown; expected: unknown }>('f2_cards');
    expect(cases).toHaveLength(30);
    for (const { name, transcript, answer, expected } of cases) expect(checkF2(answer, transcript), name).toEqual(expected);
  });
});

describe('F4 catalogue draft', () => {
  it('refuses a draft made of field names even when the source has facts', () => {
    expect(checkF4({ draft: 'Object name, description.' }, fields)).toEqual({ reason: 'invalid_answer' });
    expect(checkF4({ draft: 'Number. object_name. Date received? description! Location note.' }, fields))
      .toEqual({ reason: 'invalid_answer' });
  });

  it('drops field name sentences before, between and after approved facts', () => {
    const draft = 'Number. Rim dish. object_name. Date received? Glazed rim. description! Location note.';
    expect(checkF4({ draft }, fields)).toEqual({ draft: 'Rim dish. Glazed rim.', state: 'draft' });
  });

  it('refuses prose from an empty source', () => {
    const empty = { number: '', object_name: '', date_received: '', description: '', location_note: '' };
    expect(checkF4({ draft: 'Glazed rim.' }, empty)).toEqual({ reason: 'invalid_answer' });
  });

  it('refuses a new number', () => {
    expect(checkF4({ draft: 'The glazed rim has 9 chips.' }, fields)).toEqual({ reason: 'new_number' });
  });

  it('refuses a new name', () => {
    expect(checkF4({ draft: 'The dish came from Lumevel.' }, fields)).toEqual({ reason: 'new_name' });
  });

  it('refuses a new date even when its numbers appear in the input', () => {
    expect(checkF4({ draft: 'The dish was received on 6 June 1987.' }, fields)).toEqual({ reason: 'new_date' });
  });

  it('checks 12 good and 12 bad drafts', () => {
    const cases = readCases<{ name: string; fields: ApprovedFields; answer: unknown; expected: object }>('f4_drafts');
    expect(cases.filter(({ expected }) => 'state' in expected)).toHaveLength(12);
    expect(cases.filter(({ expected }) => 'reason' in expected)).toHaveLength(12);
    for (const { name, fields, answer, expected } of cases) expect(checkF4(answer, fields), name).toEqual(expected);
  });
});

describe('F5 duplicate candidates', () => {
  it('drops a pair with an unknown id', () => {
    expect(checkF5({ pairs: [{ ...pair, b: 'outside' }] }, records)).toEqual({ pairs: [] });
  });

  it('drops a pair whose quote is in the other record', () => {
    expect(checkF5({ pairs: [{ ...pair, quote_b: 'Rim dish' }] }, records)).toEqual({ pairs: [] });
  });

  it('checks six batches and keeps valid pairs as candidates', () => {
    const cases = readCases<{ name: string; records: BatchRecord[]; answer: unknown; expected: unknown }>('f5_batches');
    expect(cases).toHaveLength(6);
    for (const { name, records, answer, expected } of cases) expect(checkF5(answer, records), name).toEqual(expected);
  });
});
