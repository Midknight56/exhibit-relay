import rules from '../rules/register_rules.json';
import { normalise } from './numbers';
import type { CardField } from './records';

const months = ['january', 'february', 'march', 'april', 'may', 'june', 'july',
  'august', 'september', 'october', 'november', 'december'];
const isoDate = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;
const writtenDate = /^([0-9]{1,2})\s+([a-z]+)\s+([0-9]{4})$/i;
const numberPrefix = /^(?:No\.|#)\s*/i;
const accessionNumber = /^[a-z0-9]+(?:[.\/-][a-z0-9]+)*$/i;
const wordCharacter = /[\p{L}\p{M}\p{N}_]/u;

function dateText(text: string): string | undefined {
  const date = text.replace(/^Received\s+/i, '');
  if (isoDate.test(date)) return date;
  const written = writtenDate.exec(date);
  if (!written) return undefined;
  const [, day, month, year] = written;
  const monthNumber = months.indexOf(month.toLowerCase()) + 1;
  if (monthNumber === 0) return undefined;
  const monthText = String(monthNumber).padStart('MM'.length, '0');
  return `${year}-${monthText}-${day.padStart('DD'.length, '0')}`;
}

function validDate(text: string): boolean {
  const date = new Date(text);
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(text + 'T');
}

function sameNumber(value: string, quote: string): boolean {
  const withoutPrefix = quote.replace(numberPrefix, '');
  const compactValue = value.replace(/\s/g, '');
  const compactQuote = withoutPrefix.replace(/\s/g, '');
  if (!accessionNumber.test(compactValue) || !accessionNumber.test(compactQuote)) return false;
  // Unprefixed words are not evidence for an accession number.
  if (withoutPrefix === quote && !/[0-9]/.test(compactValue + compactQuote)) return false;
  return normalise(value) === normalise(withoutPrefix);
}

function containsQuote(transcript: string, quote: string): boolean {
  const startsWithWord = wordCharacter.test(quote[0]);
  const endsWithWord = wordCharacter.test(quote[quote.length - 1]);
  for (let start = transcript.indexOf(quote); start !== -1; start = transcript.indexOf(quote, start + 1)) {
    const end = start + quote.length;
    const cutsStart = startsWithWord && start > 0 && wordCharacter.test(transcript[start - 1]);
    const cutsEnd = endsWithWord && end < transcript.length && wordCharacter.test(transcript[end]);
    if (!cutsStart && !cutsEnd) return true;
  }
  return false;
}

export function checkField(transcript: string, field: CardField): CardField {
  const blank = { value: '', quote: '' };
  const { value, quote } = field;
  if (!value.trim() || !quote.trim() ||
      [...value].length > rules.card_field_value_max.value ||
      [...quote].length > rules.card_field_quote_max.value ||
      !containsQuote(transcript, quote)) return blank;

  if (value === quote) return field;
  if (numberPrefix.test(quote)) return sameNumber(value, quote) ? field : blank;
  const quotedDate = dateText(quote);
  const valueDate = dateText(value);
  if (quotedDate || valueDate) {
    return quotedDate && quotedDate === valueDate && validDate(quotedDate) ? field : blank;
  }
  return sameNumber(value, quote) ? field : blank;
}
