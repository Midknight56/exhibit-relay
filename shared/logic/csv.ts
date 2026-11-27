import rules from '../rules/register_rules.json';
import { normalise } from './numbers';
import type { ObjectRecord, PlaceRecord } from './records';

export type CsvColumns = { number: number; name: number; description?: number; place?: number };
type RegisterRow = Pick<ObjectRecord, 'number' | 'name' | 'description' | 'place_id'>;
type CsvReason = 'missing_number' | 'number_too_long' | 'name_missing' | 'name_too_long' |
  'description_too_long' | 'unknown_place' | 'duplicate_in_file' | 'malformed_csv' | 'row_limit';

interface CsvRow {
  line: number;
  cells: string[];
  malformed: boolean;
}

function csvCell(text: string): string {
  return /[",\r\n]/.test(text) ? '"' + text.replaceAll('"', '""') + '"' : text;
}

export function exportCsv(objects: readonly RegisterRow[], places: readonly Pick<PlaceRecord, 'id' | 'label'>[]): string {
  const labels = new Map(places.map(({ id, label }) => [id, label]));
  const lines = ['number,name,description,place'];
  for (const { number, name, description, place_id } of objects) {
    lines.push([number, name, description, labels.get(place_id ?? '') ?? ''].map(csvCell).join(','));
  }
  return lines.join('\r\n') + '\r\n';
}

function* readCsv(text: string): Generator<CsvRow> {
  let line = 1;
  let start = line;
  let cells: string[] = [];
  let cell = '';
  let state: 'plain' | 'quoted' | 'closed' = 'plain';
  let malformed = false;
  let hasInput = false;

  for (let index = 0; index < text.length; index += 1) {
    const char = text[index];
    const next = text[index + 1];
    const lineBreak = char === '\r' || char === '\n';
    hasInput = true;

    if (state === 'quoted') {
      if (char === '"' && next === '"') {
        cell += '"';
        index += 1;
      } else if (char === '"') {
        state = 'closed';
      } else {
        cell += char;
        if (lineBreak) {
          if (char === '\r' && next === '\n') {
            cell += next;
            index += 1;
          }
          line += 1;
        }
      }
    } else if (lineBreak) {
      yield { line: start, cells: [...cells, cell], malformed };
      if (char === '\r' && next === '\n') index += 1;
      line += 1;
      start = line;
      cells = [];
      cell = '';
      state = 'plain';
      malformed = false;
      hasInput = false;
    } else if (char === ',') {
      cells.push(cell);
      cell = '';
      state = 'plain';
    } else if (char === '"' && state === 'plain' && cell === '') {
      state = 'quoted';
    } else {
      if (state === 'closed' || char === '"') malformed = true;
      cell += char;
    }
  }
  if (hasInput) yield { line: start, cells: [...cells, cell], malformed: malformed || state === 'quoted' };
}

function rowReason(row: RegisterRow, place: string, seen: Set<string>): CsvReason | undefined {
  if ([...row.number.trim()].length < rules.object_number_min.value) return 'missing_number';
  if ([...row.number].length > rules.object_number_max.value) return 'number_too_long';
  if ([...row.name.trim()].length < rules.object_name_min.value) return 'name_missing';
  if ([...row.name].length > rules.object_name_max.value) return 'name_too_long';
  if ([...row.description].length > rules.object_description_max.value) return 'description_too_long';
  if (place !== '' && row.place_id === null) return 'unknown_place';
  if (seen.has(normalise(row.number))) return 'duplicate_in_file';
  return undefined;
}

export function importCsv(
  csv: string,
  columns: CsvColumns,
  places: readonly Pick<PlaceRecord, 'id' | 'label'>[],
): { good: RegisterRow[]; bad: { line: number; reason: CsvReason }[] } {
  const good: RegisterRow[] = [];
  const bad: { line: number; reason: CsvReason }[] = [];
  const placeIds = new Set(places.map(({ id }) => id));
  const labelIds = new Map<string, string | null>();
  for (const { id, label } of places) labelIds.set(label, labelIds.has(label) ? null : id);
  const seen = new Set<string>();
  const rows = readCsv(csv.replace(/^\uFEFF/, ''));
  const header = rows.next().value;
  if (header?.malformed) bad.push({ line: header.line, reason: 'malformed_csv' });

  let count = 0;
  for (const { line, cells, malformed } of rows) {
    count += 1;
    if (count > rules.csv_rows_max.value) {
      bad.push({ line, reason: 'row_limit' });
      continue;
    }
    if (malformed) {
      bad.push({ line, reason: 'malformed_csv' });
      continue;
    }
    const get = (index?: number) => index === undefined ? '' : cells[index] ?? '';
    const place = get(columns.place).trim();
    const row = {
      number: get(columns.number),
      name: get(columns.name),
      description: get(columns.description),
      place_id: placeIds.has(place) ? place : labelIds.get(place) ?? null,
    };
    const reason = rowReason(row, place, seen);
    if (reason) {
      bad.push({ line, reason });
    } else {
      good.push(row);
      seen.add(normalise(row.number));
    }
  }

  return { good, bad };
}
