import rules from '../rules/register_rules.json';
import enums from '../schemas/domain_enums.json';
import type { HistoryRecord } from './records';

const idPattern = new RegExp(enums.$defs.record_id.pattern);
const stampPattern = new RegExp(enums.$defs.stamp.pattern);

export function appendHistory(history: readonly HistoryRecord[], row: HistoryRecord): HistoryRecord[] {
  if (!idPattern.test(row.id) || history.some(({ id }) => id === row.id)) {
    throw new Error('Invalid or duplicate history id');
  }
  if (!stampPattern.test(row.at)) throw new Error('Invalid history time');
  const checks = [
    ['target', rules.history_target_min.value, rules.history_target_max.value],
    ['action', rules.history_action_min.value, rules.history_action_max.value],
    ['old', rules.history_old_min.value, rules.history_old_max.value],
    ['new', rules.history_new_min.value, rules.history_new_max.value],
  ] as const;
  for (const [key, min, max] of checks) {
    const length = [...row[key]].length;
    if (length < min || length > max) throw new RangeError(`Invalid history ${key} length`);
  }
  return [...history, { ...row }];
}
