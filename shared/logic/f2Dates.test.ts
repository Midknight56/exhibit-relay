import { describe, expect, it } from 'vitest';
import { checkF2 } from './aiChecks';
import shared from '../fixtures/logic/f2_date_cases.json';

describe('a date whose quote keeps the words around it', () => {
  it.each(shared.cases)('$name', ({ transcript, answer, expected }) => {
    expect(checkF2(answer, transcript).date_received).toEqual(expected);
  });
});
