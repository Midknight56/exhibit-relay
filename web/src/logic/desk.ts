import { checkF2 } from '@shared/logic/aiChecks';
import type { CardRecord, ObjectRecord } from '@shared/logic/records';
import cardSchema from '@shared/schemas/card.schema.json';

export const cardFields = cardSchema.properties.fields.required as (keyof CardRecord['fields'])[];
export type FieldName = (typeof cardFields)[number];

export function fieldMap<T>(map: (field: FieldName) => T): Record<FieldName, T> {
  return Object.fromEntries(cardFields.map((field) => [field, map(field)])) as Record<FieldName, T>;
}

export function reviewFields(answer: unknown, transcript: string) {
  const checked = checkF2(answer, transcript);
  const submitted = answer as Partial<CardRecord['fields']> | null;
  return {
    fields: fieldMap((field) => checked[field]),
    refused: cardFields.filter((field) => !!submitted?.[field]?.value?.trim() && !checked[field].value),
    donorPresent: checked.donor_present,
  };
}

export const transcriptLines = (text: string) => text.split(/\r\n|[\r\n\u0085\u2028\u2029]/u);
/** The same line breaks, for walking a text with each line's place in it. */
export const lineBreaks = /\r\n|[\r\n\u0085\u2028\u2029]/gu;

export function recordSources(object: ObjectRecord, cards: readonly CardRecord[]) {
  const linked = object.card_ids.map((id) => cards.find((card) => card.id === id))
    .filter((card): card is CardRecord => card?.state === 'approved');
  return fieldMap((field) => {
    const recordValue = field === 'number' ? object.number : field === 'object_name' ? object.name
      : field === 'description' ? object.description : undefined;
    const card = linked.find((row) => row.fields[field].value === recordValue) ??
      (recordValue === undefined ? linked.find((row) => row.fields[field].value) : undefined);
    const quote = card?.fields[field].quote;
    const line = quote && card?.fields[field].value.trim() ? transcriptLines(card.transcript).find((text) => text.includes(quote)) ?? quote : null;
    const value = (recordValue ?? card?.fields[field].value ?? '').trim();
    return { cardId: card?.id ?? linked[0]?.id ?? null, line, value };
  });
}
