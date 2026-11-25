/** Cloud sends that are asked every time (as on Android): field finding, the description draft, the batch compare. */
const ASKS_EVERY_TIME: ReadonlySet<string> = new Set(['f2_fields', 'f4_description', 'f5_pairs']);

/** True when What goes up may offer "Do not ask again" for this feature, and a saved yes may count. */
export const mayRemember = (feature: string): boolean => !ASKS_EVERY_TIME.has(feature);
