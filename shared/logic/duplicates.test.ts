import { expect, it } from 'vitest';
import { duplicateGroups } from './duplicates';

it('groups each object once and orders groups and members by number and id', () => {
  const objects = [
    { id: 'f', number: '2026.2.9' },
    { id: 'e', number: '2026.2.9' },
    { id: 'd', number: '2026.1.1' },
    { id: 'c', number: '2026.1.1' },
    { id: 'b', number: '2026-01-01' },
    { id: 'a', number: '2026.1.10' },
  ];
  const expected = [
    { number: '2026.1.1', kind: 'near', object_ids: ['b', 'c', 'd'] },
    { number: '2026.2.9', kind: 'exact', object_ids: ['e', 'f'] },
  ];
  expect(duplicateGroups(objects)).toEqual(expected);
  expect(duplicateGroups([...objects].reverse())).toEqual(expected);
  expect(duplicateGroups(objects.slice(-1))).toEqual([]);
});