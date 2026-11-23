const lineBreak = /\r\n|[\r\n\u0085\u2028\u2029]/u;

function lineKey(line: string): string {
  return line.toLowerCase().replace(/[\s\p{P}]/gu, '');
}

export function removeDonorLines(transcript: string, donorText: string | null): string {
  if (!donorText) return transcript;
  const marked = new Set(donorText.split(lineBreak).map(lineKey).filter(Boolean));
  const parts = transcript.split(new RegExp(`(${lineBreak.source})`, 'u'));
  const kept: string[] = [];
  let separator = '';

  for (let index = 0; index < parts.length;) {
    const line = parts[index++];
    const after = parts[index++] ?? '';
    // A line that holds any marked words goes out whole, so a part the person marked never goes up.
    const key = lineKey(line);
    if (key && [...marked].some(mark => key.includes(mark))) continue;
    kept.push(separator, line);
    separator = after;
  }

  return kept.join('');
}
