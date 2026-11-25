import Ajv2020 from 'ajv/dist/2020.js';
import addFormats from 'ajv-formats';
import rules from '../rules/ai_rules.json';
import domain from '../schemas/domain_enums.json';
import cardText from '../schemas/ai/f1_card_text.schema.json';
import cardFields from '../schemas/ai/f2_fields.schema.json';
import description from '../schemas/ai/f4_description.schema.json';
import pairs from '../schemas/ai/f5_pairs.schema.json';

type CardText = { text: string };
type Field = { value: string; quote: string };
type Pair = { a: string; b: string; quote_a: string; quote_b: string; why: string };
type Candidate = Pair & { kind: 'candidate' };
type DraftCheck = { draft: string; state: 'draft' } | { reason: 'invalid_answer' | 'new_number' | 'new_date' | 'new_name' };

const fieldNames = ['number', 'object_name', 'date_received', 'description', 'location_note'] as const;
type FieldName = (typeof fieldNames)[number];
type CheckedFields = Record<FieldName, Field> & { donor_present: boolean };
export type ApprovedFields = Record<FieldName, string>;
export type BatchRecord = { id: string; number: string; name: string; description: string };

const ajv = new Ajv2020({ strict: true, ownProperties: true }).addSchema(domain);
addFormats(ajv, ['date']);
const isDate = ajv.compile<string>({ type: 'string', format: 'date' });
const validCardText = ajv.compile<CardText>({
  ...cardText,
  properties: { text: { ...cardText.properties.text, maxLength: rules.card_text_max_length.value } },
});
const field = cardFields.$defs.field;
ajv.addSchema({
  ...cardFields,
  $defs: {
    field: {
      ...field,
      properties: {
        value: { ...field.properties.value, maxLength: rules.field_value_max_length.value },
        quote: { ...field.properties.quote, maxLength: rules.field_quote_max_length.value },
      },
    },
  },
});
const validField = ajv.compile<Field>({ $ref: `${cardFields.$id}#/$defs/field` });
const validDraft = ajv.compile<{ draft: string }>({
  ...description,
  properties: { draft: { ...description.properties.draft, maxLength: rules.description_max_length.value } },
});
ajv.addSchema({
  ...pairs,
  $defs: { ...pairs.$defs, quote: { ...pairs.$defs.quote, maxLength: rules.description_max_length.value } },
});
const validPair = ajv.compile<Pair>({ $ref: `${pairs.$id}#/$defs/pair` });

const months = [
  'January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December',
];
const monthWord = [...new Set([...months, ...months.map(month => month.slice(0, 'Jan'.length)), 'Sept'])].join('|');
const dayWord = /\d+(?:st|nd|rd|th)?/.source;
const yearWord = /\d\d\d\d/.source;
const dayFirst = new RegExp(`^(?<day>${dayWord})\\s+(?<month>${monthWord})\\.?\\s+(?<year>${yearWord})$`, 'iu');
const monthFirst = new RegExp(`^(?<month>${monthWord})\\.?\\s+(?<day>${dayWord})[\\s,]+(?<year>${yearWord})$`, 'iu');
const isoDate = /^(?<year>\d\d\d\d)-(?<month>\d\d?)-(?<day>\d\d?)$/u;

function normalizeDate(value: string): string {
  const text = value.trim();
  const parts = (dayFirst.exec(text) ?? monthFirst.exec(text) ?? isoDate.exec(text))?.groups;
  if (!parts) return text;

  const month = /^\d/u.test(parts.month)
    ? parts.month
    : String(months.findIndex(name => name.toLowerCase().startsWith(parts.month.toLowerCase())) + 1);
  const day = parts.day.replace(/(?:st|nd|rd|th)$/iu, '');
  const normalized = `${parts.year}-${month.padStart('MM'.length, '0')}-${day.padStart('DD'.length, '0')}`;
  return isDate(normalized) ? normalized : text;
}

function record(value: unknown): Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : {};
}

function exactQuote(source: string, quote: string): boolean {
  if (!quote.trim()) return false;
  const escaped = quote.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const edge = /[\p{L}\p{M}\p{N}]/u.source;
  const left = /^[\p{L}\p{M}\p{N}]/u.test(quote) ? `(?<!${edge})` : '';
  const right = /[\p{L}\p{M}\p{N}]$/u.test(quote) ? `(?!${edge})` : '';
  return new RegExp(`${left}${escaped}${right}`, 'u').test(source);
}

export function checkF1(answer: unknown): { proposal: CardText } | null {
  return validCardText(answer) && answer.text.trim() ? { proposal: { text: answer.text } } : null;
}

export function checkF2(answer: unknown, transcript: string): CheckedFields {
  const supplied = record(answer);
  const checked = Object.fromEntries(fieldNames.map(name => {
    const proposed = supplied[name];
    let result: Field = { value: '', quote: '' };
    if (validField(proposed) && proposed.value.trim() && exactQuote(transcript, proposed.quote)) {
      const { value, quote } = proposed;
      const matches = name === 'date_received' ? normalizeDate(value) === normalizeDate(quote)
        : name === 'number' ? value === quote.trim().replace(/^(?:No\.|#)\s*/iu, '')
        : value === quote;
      if (matches) result = { value, quote };
      else if (name === 'date_received') {
        const written = onlyDate(quote);
        if (written && normalizeDate(value) === normalizeDate(written)) result = { value, quote: written };
      }
    }
    return [name, result];
  })) as Record<FieldName, Field>;
  return { ...checked, donor_present: supplied.donor_present === true && transcript.trim() !== '' };
}

const datePattern = new RegExp([
  `\\b${yearWord}[-/]\\d\\d?[-/]\\d\\d?\\b`,
  `\\b\\d\\d?[-/]\\d\\d?[-/](?:${yearWord}|\\d\\d)\\b`,
  `\\b${dayWord}\\s+(?:${monthWord})(?:\\.?[\\s,]+${yearWord})?\\b`,
  `\\b(?:${monthWord})\\.?\\s+(?:${yearWord}|${dayWord}(?:[\\s,]+${yearWord})?)\\b`,
].join('|'), 'giu');

/** The one date a quote holds, as written. A model may keep the words around it: "Received 20 November 2026". */
function onlyDate(quote: string): string | null {
  const found = [...quote.matchAll(datePattern)];
  return found.length === 1 ? found[0]![0] : null;
}
const numberPattern = /[+\-−]?(?:\p{N}+(?:[.,/:-]\p{N}+)*|[.,]\p{N}+)(?:e[+\-]?\d+)?/giu;
const numberWords = [
  'zero', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine',
  'ten', 'eleven', 'twelve', 'thirteen', 'fourteen', 'fifteen', 'sixteen', 'seventeen', 'eighteen', 'nineteen',
  'twenty', 'thirty', 'forty', 'fifty', 'sixty', 'seventy', 'eighty', 'ninety',
  'hundred', 'thousand', 'million', 'billion',
  'first', 'second', 'third', 'fourth', 'fifth', 'sixth', 'seventh', 'eighth', 'ninth',
  'tenth', 'eleventh', 'twelfth', 'thirteenth', 'fourteenth', 'fifteenth', 'sixteenth', 'seventeenth', 'eighteenth', 'nineteenth',
  'twentieth', 'thirtieth', 'fortieth', 'fiftieth', 'sixtieth', 'seventieth', 'eightieth', 'ninetieth',
];
const numberWord = `(?:${numberWords.join('|')})`;
const writtenNumberPattern = new RegExp(`\\b${numberWord}(?:[\\s-]+${numberWord})*\\b`, 'giu');
const wordPattern = /[\p{L}\p{N}][\p{L}\p{M}\p{N}]*/gu;
const sentences = new Intl.Segmenter('en', { granularity: 'sentence' });

function factKey(value: string): string {
  return value.toLowerCase().replace(/\s+/gu, ' ');
}

function facts(values: readonly string[], ...patterns: RegExp[]): Set<string> {
  return new Set(values.flatMap(value => patterns.flatMap(pattern =>
    (value.match(pattern) ?? []).map(factKey),
  )));
}

export function checkF4(answer: unknown, fields: ApprovedFields): DraftCheck {
  if (!validDraft(answer) || !answer.draft.trim()) return { reason: 'invalid_answer' };
  const { draft } = answer;
  const input = fieldNames.map(name => fields[name]);
  const dateSources = input.map(factKey);
  if ([...facts([draft], datePattern)].some(date => !dateSources.some(source => exactQuote(source, date)))) {
    return { reason: 'new_date' };
  }
  const inputNumbers = facts(input, numberPattern, writtenNumberPattern);
  if ([...facts([draft], numberPattern, writtenNumberPattern)].some(number => !inputNumbers.has(number))) {
    return { reason: 'new_number' };
  }

  const inputWords = facts(input, wordPattern);
  for (const { segment } of sentences.segment(draft)) {
    const words = segment.match(wordPattern) ?? [];
    if (words.slice(1).some(word => /^[\p{Lu}\p{Lt}]/u.test(word) && !inputWords.has(word.toLowerCase()))) {
      return { reason: 'new_name' };
    }
  }
  return { draft, state: 'draft' };
}

function quotesRecord(source: BatchRecord, quote: string): boolean {
  return [source.number, source.name, source.description].some(text => exactQuote(text, quote));
}

export function checkF5(answer: unknown, batch: readonly BatchRecord[]): { pairs: Candidate[] } {
  const proposed = record(answer).pairs;
  if (!Array.isArray(proposed)) return { pairs: [] };
  const records = new Map(batch.slice(0, rules.batch_max.value).map(item => [item.id, item]));
  const candidates: Candidate[] = [];
  for (const pair of proposed) {
    if (!validPair(pair) || pair.a === pair.b) continue;
    const a = records.get(pair.a);
    const b = records.get(pair.b);
    if (a && b && quotesRecord(a, pair.quote_a) && quotesRecord(b, pair.quote_b)) {
      candidates.push({ ...pair, kind: 'candidate' });
    }
  }
  return { pairs: candidates };
}
