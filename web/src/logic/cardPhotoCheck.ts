export function cardPhotoAfter(
  previous: string | null, change: 'photo' | 'edit' | 'paste' | 'save', text = '',
): string | null {
  switch (change) {
    case 'photo': return text.trim() ? text : null;
    case 'edit': return text.trim() ? previous : null;
    case 'paste':
    case 'save': return null;
  }
}

export function cardPhotoDigitWords(photo: string | null): string[] | null {
  if (photo === null) return null;
  const words = photo.match(/[\p{L}\p{M}\p{N}]+(?:[-:./_'’][\p{L}\p{M}\p{N}]+)*/gu) ?? [];
  return [...new Set(words.filter((word) => /\p{Nd}/u.test(word)))];
}
