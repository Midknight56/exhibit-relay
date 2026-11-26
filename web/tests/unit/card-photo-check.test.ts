import { expect, it } from 'vitest';
import { cardPhotoAfter, cardPhotoDigitWords } from '../../src/logic/cardPhotoCheck';

it.each([
  ['ab  O7', 'ab  07', ['07']],
  ['L0T l-2O', 'L0T 1-2O', ['L0T', '1-2O']],
  ['Recieved', 'Received', []],
] as const)('checks the photo for %s and keeps the original digit words during edits', (card, read, digits) => {
  const photo = cardPhotoAfter(null, 'photo', read);
  expect(cardPhotoDigitWords(photo)).toEqual(digits);
  expect(cardPhotoDigitWords(cardPhotoAfter(photo, 'edit', card))).toEqual(digits);
});

it('lists digit words once in reading order for the current picture', () => {
  const first = cardPhotoAfter(null, 'photo', 'ab  07');
  const next = cardPhotoAfter(first, 'photo', 'L0T 1-2O, L0T\n١٢ 07 1-2O');
  expect(cardPhotoDigitWords(next)).toEqual(['L0T', '1-2O', '١٢', '07']);
  expect(cardPhotoAfter(next, 'photo', '   ')).toBeNull();
  expect(cardPhotoAfter(next, 'photo')).toBeNull();
});

it('keeps numeric punctuation and a leading currency sign inside digit words', () => {
  expect(cardPhotoDigitWords('$1,250.00 1,250 4, 5 Total 12.')).toEqual(['$1,250.00', '1,250', '4', '5', '12']);
});

it('keeps a right quote inside a digit word and never returns mojibake', () => {
  const words = cardPhotoDigitWords("L\u20198x");
  expect(words).toEqual(["L\u20198x"]);
  expect(words?.join('')).not.toMatch(/[\u00e2\u20ac\u2122]/u);
});

it('ends the check on paste, clear or save and keeps it off for typed or pasted text', () => {
  const photo = cardPhotoAfter(null, 'photo', 'L0T 1-2O');
  expect(photo).not.toBeNull();
  for (const change of ['paste', 'edit', 'save'] as const) {
    const ended = cardPhotoAfter(photo, change);
    expect(cardPhotoDigitWords(ended)).toBeNull();
    expect(cardPhotoAfter(ended, 'edit', 'ab  O7')).toBeNull();
  }
  expect(cardPhotoAfter(null, 'paste', 'Recieved')).toBeNull();
});
