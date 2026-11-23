export function normalise(number: string): string {
  return number
    .trim()
    .toLowerCase()
    .replace(/\s+/g, '')
    .replace(/o/g, '0')
    .replace(/[il]/g, '1')
    .split(/[.\/-]/)
    .map((part) => part.replace(/^0+(?=.)/, ''))
    .join('.');
}
