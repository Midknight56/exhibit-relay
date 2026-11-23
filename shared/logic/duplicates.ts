import { normalise } from './numbers';
import { compareText, type ObjectRecord } from './records';

export interface DuplicateGroup {
  number: string;
  kind: 'exact' | 'near';
  object_ids: string[];
}

export function duplicateGroups(objects: readonly Pick<ObjectRecord, 'id' | 'number'>[]): DuplicateGroup[] {
  const byNumber = new Map<string, Map<string, string>>();
  for (const { id, number } of objects) {
    const key = normalise(number);
    const group = byNumber.get(key) ?? new Map<string, string>();
    group.set(id, number);
    byNumber.set(key, group);
  }

  const groups: DuplicateGroup[] = [];
  for (const [number, group] of byNumber) {
    if (group.size <= 1) continue;
    groups.push({
      number,
      kind: new Set(group.values()).size === 1 ? 'exact' : 'near',
      object_ids: [...group.keys()].sort(compareText),
    });
  }
  return groups.sort((left, right) => compareText(left.number, right.number));
}
