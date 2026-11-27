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
const dottedDateText = '\\d{4}\\.\\d{2}\\.\\d{2}';
const dottedDate = new RegExp(`^${dottedDateText}$`, 'u');

function normalizeDate(value: string): string | null {
  const text = value.trim();
  if (dottedDate.test(text)) {
    const normalized = text.replace(/\./gu, '-');
    return isDate(normalized) ? normalized : null;
  }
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

function exactQuote(source: string, quote: string, wholeCode = false): boolean {
  if (!quote.trim()) return false;
  const escaped = quote.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const edge = /[\p{L}\p{M}\p{N}]/u.source;
  const leftEdge = wholeCode ? `${edge}|${edge}\\|` : edge;
  const rightEdge = wholeCode ? `${edge}|\\|${edge}` : edge;
  const left = /^[\p{L}\p{M}\p{N}]/u.test(quote) ? `(?<!${leftEdge})` : '';
  const right = /[\p{L}\p{M}\p{N}]$/u.test(quote) ? `(?!${rightEdge})` : '';
  return new RegExp(`${left}${escaped}${right}`, 'u').test(source);
}

const nonAccession = new RegExp(String.raw`\b(?:packing[ \t]+slip|not[ \t]+(?:accessioned|(?:an?[ \t]+|the[ \t]+)?accession(?:[ \t]+(?:number|no\.?))?)|crossed[ \t]+out)\b|(?:^|[ \t]{2,}|[\u2022|])[ \t]*(?:received|recieved|rec['\u2019]?d|recv\.?|receipt(?:[ \t]+date)?)(?=[ \t:]|$)`, 'iu');

function accessionEvidence(transcript: string) {
  return transcript.split(/([;\r\n\u0085\u2028\u2029]|[ \t]+\|[ \t]+)/u)
    .map(part => nonAccession.test(part) ? '\n' : part).join('');
}

export function checkF1(answer: unknown): { proposal: CardText } | null {
  return validCardText(answer) && answer.text.trim() ? { proposal: { text: answer.text } } : null;
}

export function checkF2(answer: unknown, transcript: string): CheckedFields {
  return checkCardFields(answer, transcript, accessionEvidence(transcript));
}

const foldWhitespace = (text: string) => text.replace(/[\s\u0085]+/gu, ' ');

function checkCardFields(answer: unknown, transcript: string, numberSource: string): CheckedFields {
  const supplied = record(answer);
  const fieldEvidence = foldWhitespace(transcript);
  const numberEvidence = foldWhitespace(numberSource);
  const checked = Object.fromEntries(fieldNames.map(name => {
    const proposed = supplied[name];
    let result: Field = { value: '', quote: '' };
    const isNumber = name === 'number';
    if (validField(proposed) && foldWhitespace(proposed.value).trim()) {
      const { value, quote } = proposed;
      const exact = exactQuote(isNumber ? numberSource : transcript, quote, isNumber);
      const foldedQuote = foldWhitespace(quote);
      if (!exact && !exactQuote(isNumber ? numberEvidence : fieldEvidence, foldedQuote, isNumber)) {
        return [name, result];
      }
      const date = name === 'date_received' ? normalizeDate(value) : null;
      const foldedValue = foldWhitespace(value);
      const matches = name === 'date_received' ? date !== null && date === normalizeDate(quote)
        : isNumber ? value === quote.trim().replace(/^(?:No\.|#)\s*/iu, '')
        : foldedValue === foldedQuote;
      const shownValue = isNumber || name === 'date_received' || (exact && value === quote) ? value : foldedValue;
      if (matches) result = { value: shownValue, quote };
      else if (date !== null) {
        const written = onlyDate(quote);
        if (written && date === normalizeDate(written)) result = { value, quote: written };
      }
    }
    return [name, result];
  })) as Record<FieldName, Field>;
  return { ...checked, donor_present: supplied.donor_present === true && transcript.trim() !== '' };
}

const dateParts = [
  `\\b${yearWord}[-/]\\d\\d?[-/]\\d\\d?\\b`,
  `\\b\\d\\d?[-/]\\d\\d?[-/](?:${yearWord}|\\d\\d)\\b`,
  `\\b${dayWord}\\s+(?:${monthWord})(?:\\.?[\\s,]+${yearWord})?\\b`,
  `\\b(?:${monthWord})\\.?\\s+(?:${yearWord}|${dayWord}(?:[\\s,]+${yearWord})?)\\b`,
];
const datePattern = new RegExp(dateParts.join('|'), 'giu');
const receivedDatePattern = new RegExp([
  ...dateParts,
  `(?<!\\d\\.)\\b${dottedDateText}\\b(?!\\.\\d)`,
].join('|'), 'giu');

/** The one date a quote holds, as written. A model may keep the words around it: "Received 20 November 2026". */
function onlyDate(quote: string, pattern = receivedDatePattern): string | null {
  const found = quote.match(pattern);
  if (found?.length !== 1) return null;
  const written = found[0]!;
  return dottedDate.test(written) && normalizeDate(written) === null ? null : written;
}
// A label must start a line or follow a clear divider. Copy the whole code after it.
const accessionLabel = new RegExp(String.raw`(?:^|[|;\r\n]|[ \t]{2,})[ \t]*(?:(?:accession[ \t]+)?no\.|accession(?:[ \t]+number)?[ \t]*:|cat\.|#)[ \t]*((?:[A-Z]{1,8}[ \t]+)?[A-Z0-9]+(?:[./|-][A-Z0-9]+)*)(?![\p{L}\p{M}\p{N}_./-]|\|[\p{L}\p{M}\p{N}])`, 'giu');
const receivedLabel = new RegExp(String.raw`(?:^|[|;\r\n]|[ \t]{2,})[ \t]*(?:received|rec['\u2019]?d)[ \t:]+([^\r\n;|]+?)(?=[ \t]{2,}|[|;\r\n]|$)`, 'gi');
const locationLabel = new RegExp(String.raw`(?:^|[|;\r\n]|[ \t]{2,})[ \t]*(?:location|storage(?:[ \t]+location)?)[ \t]*:[ \t]*([^\r\n;|]+?)(?=[ \t]{2,}|[|;\r\n]|$)`, 'gi');
const numericSlash = new RegExp(String.raw`^(?:(\d{4})\/(\d{1,2})\/(\d{1,2})|(\d{1,2})\/(\d{1,2})\/\d{2,4})$`);
const ambiguousSlash = (value: string) => {
  const match = numericSlash.exec(value);
  if (!match) return false;
  const [, , first, second, reversedFirst, reversedSecond] = match;
  return Number(first ?? reversedFirst) <= months.length && Number(second ?? reversedSecond) <= months.length;
};

function writtenOnce(values: string[]) {
  const unique = [...new Set(values)];
  return unique.length === 1 ? unique[0] : undefined;
}

const verbatim = (value: string) => ({ value, quote: value });

export function checkDeviceCardFields(answer: unknown, transcript: string, leftOut: readonly string[]) {
  const submitted = record(answer);
  const original = checkCardFields(submitted, transcript, transcript);
  const wasProposed = (name: FieldName) => {
    const field = record(submitted[name]);
    return leftOut.includes(name) || !!(field.value || field.quote);
  };
  const canRecover = (name: FieldName) => !!original[name].value || !wasProposed(name);
  const codes = [...accessionEvidence(transcript).matchAll(accessionLabel)].map(match => match[1]!)
    .filter(code => /\d/.test(code) && !onlyDate(code, datePattern));
  const labelledCode = writtenOnce(codes);
  let number: Field | null = null;
  if (labelledCode && canRecover('number')) {
    number = labelledCode === original.number.value ? original.number : verbatim(labelledCode);
  } else if (!codes.length && exactQuote(foldWhitespace(transcript.replace(datePattern, ' ')), foldWhitespace(original.number.quote))) {
    number = original.number;
  }
  const received = writtenOnce([...transcript.matchAll(receivedLabel)].flatMap(match => {
    const text = match[1]!.trim();
    return onlyDate(text) === text && !ambiguousSlash(text) ? [text] : [];
  }));
  const originalDate = original.date_received;
  const writtenDate = onlyDate(originalDate.quote);
  let date: Field | null = null;
  if (writtenDate && !ambiguousSlash(writtenDate)) {
    date = writtenDate === originalDate.quote ? originalDate : verbatim(writtenDate);
  } else if (received && canRecover('date_received')) {
    date = verbatim(received);
  }
  const location = writtenOnce([...transcript.matchAll(locationLabel)].map(match => match[1]!.trim()).filter(Boolean));
  const checked = checkF2({
    ...submitted, number, date_received: date,
    location_note: location && !wasProposed('location_note') ? verbatim(location) : original.location_note,
  }, transcript);
  const refused = fieldNames.filter(name => !checked[name].value && wasProposed(name));
  return { checked, refused };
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
const fieldNamesOnly = /^(?:(?:number|object name|date received|description|location note)(?: |$))+$/iu;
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
  const pieces = answer.draft.split(/(?<=[.!?])(?=\s)/u);
  const kept = pieces.filter(piece => !fieldNamesOnly.test((piece.match(wordPattern) ?? []).join(' ')));
  const removedFieldName = kept.length !== pieces.length;
  const draft = removedFieldName ? kept.join('').trim() : answer.draft;
  const draftWords = (draft.match(wordPattern) ?? []).join(' ');
  const input = fieldNames.map(name => fields[name]);
  if ((removedFieldName && !draftWords) || fieldNamesOnly.test(draftWords) || input.every(value => !value.trim())) {
    return { reason: 'invalid_answer' };
  }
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

/** A number keeps its written unit and context. A clause can also join complete approved fields. */
export function checkDeviceDraft(answer: unknown, fields: ApprovedFields): DraftCheck {
  const checked = checkF4(answer, fields);
  if (!('draft' in checked)) return checked;
  const asWritten = (text: string) => text.replace(/\s+/gu, ' ').trim();
  const hasNumber = (text: string) => facts([text], numberPattern, writtenNumberPattern, datePattern).size > 0;
  const source = fieldNames.map(name => asWritten(fields[name])).filter(Boolean);
  const numericFields = source.filter(hasNumber);
  const exactCopies = (text: string, remaining: readonly string[]): boolean => remaining.some(field =>
    text === field || text.startsWith(field + ' ') &&
      exactCopies(text.slice(field.length + 1), remaining.filter(value => value !== field)));
  const clauses = (text: string) => asWritten(text).split(/;|[.!?](?:\s+|$)/u).map(piece => piece.trim()).filter(Boolean);
  const sourceClauses = new Set(source.flatMap(clauses));
  if (clauses(checked.draft).some(piece => hasNumber(piece) &&
    !sourceClauses.has(piece) && !exactCopies(piece, numericFields))) return { reason: 'new_number' };
  return checked;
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
