import { expect, it } from 'vitest';
import cases from '../fixtures/logic/numbers_cases.json';
import { normalise } from './numbers';

it.each(cases.normalised)('normalises $input to $expected', ({ input, expected }) => {
  expect(normalise(input)).toBe(expected);
});

it.each(cases.pairs)('compares $left and $right', ({ left, right, match }) => {
  expect(normalise(left) === normalise(right)).toBe(match);
});