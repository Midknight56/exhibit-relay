import { expect, it } from 'vitest';
import records from '../fixtures/logic/domain_records.json';
import { appendHistory } from './history';

it('appends an approval without changing the old list or rows', () => {
  const first = Object.freeze(records.history);
  const previous = Object.freeze([first]);
  const approval = { ...first, id: 'hist-2', old: 'reviewed', new: 'approved' };
  expect(appendHistory(previous, approval)).toEqual([first, approval]);
  expect(previous).toEqual([first]);
});

it('checks text and rejects an existing history id', () => {
  const row = records.history;
  expect(() => appendHistory([row], { ...row, new: 'approved' })).toThrow(/id/i);
  expect(() => appendHistory([], { ...row, old: 'x'.repeat(2001) })).toThrow(/old/i);
  expect(() => appendHistory([], { ...row, new: 'x'.repeat(2001) })).toThrow(/new/i);
});