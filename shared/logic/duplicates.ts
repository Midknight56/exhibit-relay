import { normalise } from './numbers';
import { compareText, type HistoryRecord, type ObjectRecord } from './records';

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

export function keptPairs(history: readonly HistoryRecord[]) {
  const sets = history.filter(({ action }) => action === 'keep')
    .map(({ target, old, new: members }) => new Set(old ? [target, members] : members.split(',')));
  return (a: string, b: string) => sets.some((ids) => ids.has(a) && ids.has(b));
}

export function unresolvedDuplicateGroups(
  objects: readonly Pick<ObjectRecord, 'id' | 'number'>[],
  isKept: ReturnType<typeof keptPairs>,
) {
  return duplicateGroups(objects).filter(({ object_ids }) =>
    object_ids.some((a, i) => object_ids.slice(i + 1).some((b) => !isKept(a, b))));
}
