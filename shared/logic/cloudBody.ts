import rules from '../rules/ai_rules.json';
import type { ApprovedFields, BatchRecord } from './aiChecks';
import { removeDonorLines } from './donorLines';

type CardInput = { transcript: string; donor_text: string | null; consent?: boolean };
type CardBody = { transcript: string };
type BatchInput = { records: readonly BatchRecord[] };
type BatchBody = { records: BatchRecord[] };

function text(value: string): string {
  if (typeof value !== 'string') throw new TypeError('Expected text');
  return value;
}

export function cloudBody(feature: 'F1', input?: unknown): never;
export function cloudBody<T extends CardInput>(feature: 'F2', input: T): CardBody;
export function cloudBody<T extends ApprovedFields>(feature: 'F4', input: T): ApprovedFields;
export function cloudBody<T extends BatchInput>(feature: 'F5', input: T): BatchBody;
export function cloudBody(...[feature, input]:
  ['F1', unknown?] | ['F2', CardInput] | ['F4', ApprovedFields] | ['F5', BatchInput]
): CardBody | ApprovedFields | BatchBody {
  switch (feature) {
    case 'F1':
      throw new Error('F1 is ONLY_ON_DEVICE');
    case 'F2': {
      if (input.consent !== true) throw new Error('F2 cloud fallback requires consent');
      const donorText = input.donor_text === null ? null : text(input.donor_text);
      return { transcript: removeDonorLines(text(input.transcript), donorText) };
    }
    case 'F4':
      return {
        number: text(input.number),
        object_name: text(input.object_name),
        date_received: text(input.date_received),
        description: text(input.description),
        location_note: text(input.location_note),
      };
    case 'F5':
      return {
        records: input.records.slice(0, rules.batch_max.value).map(record => ({
          id: text(record.id),
          number: text(record.number),
          name: text(record.name),
          description: text(record.description),
        })),
      };
  }
}
