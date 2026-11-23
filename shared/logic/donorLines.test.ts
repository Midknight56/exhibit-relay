import { expect, it } from 'vitest';
import { removeDonorLines } from './donorLines';

it('removes all marked lines despite different case, spacing or punctuation', () => {
  const transcript = 'Loop handle\r\nGIVEN  BY  A.Sample!\r\nShelf 8\r\nGiven by A Sample\r\nFROM B.  Sample';
  const marked = 'Given by A. Sample\nFrom B Sample';
  expect(removeDonorLines(transcript, marked)).toBe('Loop handle\r\nShelf 8');
});

it('leaves unmarked lines and their original text intact', () => {
  const transcript = '  Flat top\n\nShelf 8, lower box\n';
  expect(removeDonorLines(transcript, 'Given by A. Sample\n!!!')).toBe(transcript);
  expect(removeDonorLines(transcript, null)).toBe(transcript);
});

it('removes a whole line that holds a marked part, so the marked words never go up', () => {
  const transcript = 'Flat top\nGiven by A. Sample and a helper, 4 June 1987\nShelf 8';
  expect(removeDonorLines(transcript, 'given by a sample')).toBe('Flat top\nShelf 8');
});
