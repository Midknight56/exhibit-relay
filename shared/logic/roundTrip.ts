import Ajv2020, { type ValidateFunction } from 'ajv/dist/2020.js';
import rules from '../rules/register_rules.json';
import cardSchema from '../schemas/card.schema.json';
import enums from '../schemas/domain_enums.json';
import historySchema from '../schemas/history.schema.json';
import objectSchema from '../schemas/object.schema.json';
import placeSchema from '../schemas/place.schema.json';
import settingsSchema from '../schemas/settings.schema.json';
import deviceOnly from '../tables/device_only.json';
import { compareText } from './records';
import type { CardRecord, HistoryRecord, ObjectRecord, PlaceRecord, SettingsRecord, WorkspaceRecords } from './records';

const omittedKeys = new Set([...deviceOnly, 'unknowns']);

function byId<T extends { id: string }>(records: readonly T[]): T[] {
  return [...records].sort((left, right) => compareText(left.id, right.id));
}

export function exportJson(workspace: WorkspaceRecords): string {
  return JSON.stringify({
    settings: byId(workspace.settings),
    cards: byId(workspace.cards),
    objects: byId(workspace.objects),
    places: byId(workspace.places),
    history: byId(workspace.history),
  }, (key, value: unknown) => {
    if (omittedKeys.has(key)) return undefined;
    if (isRecord(value)) return Object.fromEntries(Object.keys(value).sort(compareText).map((key) => [key, value[key]]));
    return value;
  });
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function textLimits(min: { value: number }, max: { value: number }) {
  return { type: 'string', minLength: min.value, maxLength: max.value };
}

const ajv = new Ajv2020();
ajv.addSchema([
  enums, cardSchema, settingsSchema,
  {
    ...objectSchema,
    properties: {
      ...objectSchema.properties,
      number: textLimits(rules.object_number_min, rules.object_number_max),
      name: textLimits(rules.object_name_min, rules.object_name_max),
      description: textLimits(rules.object_description_min, rules.object_description_max),
      card_ids: { ...objectSchema.properties.card_ids, maxItems: rules.object_card_ids_max.value },
      revision: { type: 'integer', minimum: rules.object_revision_min.value, maximum: rules.object_revision_max.value },
    },
  },
  {
    ...placeSchema,
    properties: {
      ...placeSchema.properties,
      label: textLimits(rules.place_label_min, rules.place_label_max),
      revision: { type: 'integer', minimum: rules.place_revision_min.value, maximum: rules.place_revision_max.value },
    },
  },
  {
    ...historySchema,
    properties: {
      ...historySchema.properties,
      target: textLimits(rules.history_target_min, rules.history_target_max),
      action: textLimits(rules.history_action_min, rules.history_action_max),
      old: textLimits(rules.history_old_min, rules.history_old_max),
      new: textLimits(rules.history_new_min, rules.history_new_max),
    },
  },
]);

function parseRecords<T extends { id: string }>(
  rows: unknown,
  validator: ValidateFunction<T>,
  collection: keyof WorkspaceRecords,
): T[] {
  if (!Array.isArray(rows)) throw new TypeError(`Missing ${collection} list`);
  const seen = new Set<string>();
  return rows.map((row: unknown) => {
    const record = isRecord(row)
      ? Object.fromEntries(Object.entries(row).filter(([key]) => !omittedKeys.has(key)))
      : row;
    // The export omits the derived field. The object schema requires a null placeholder.
    if (collection === 'objects' && isRecord(record)) record.unknowns = null;
    if (!validator(record)) throw new TypeError(`Invalid ${collection} record: ${ajv.errorsText(validator.errors)}`);
    if (seen.has(record.id)) throw new TypeError(`Duplicate ${collection} id: ${record.id}`);
    seen.add(record.id);
    return record;
  });
}

export function importJson(json: string): WorkspaceRecords {
  const workspace: unknown = JSON.parse(json);
  if (!isRecord(workspace)) throw new TypeError('Invalid workspace');
  return {
    settings: parseRecords(workspace.settings, ajv.getSchema<SettingsRecord>(settingsSchema.$id)!, 'settings'),
    cards: parseRecords(workspace.cards, ajv.getSchema<CardRecord>(cardSchema.$id)!, 'cards'),
    objects: parseRecords(workspace.objects, ajv.getSchema<ObjectRecord>(objectSchema.$id)!, 'objects'),
    places: parseRecords(workspace.places, ajv.getSchema<PlaceRecord>(placeSchema.$id)!, 'places'),
    history: parseRecords(workspace.history, ajv.getSchema<HistoryRecord>(historySchema.$id)!, 'history'),
  };
}
