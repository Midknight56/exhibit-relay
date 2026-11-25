/**
 * The cloud sends that may offer "Do not ask again": none, as on Android. Every send is shown first, and a yes saved
 * earlier never counts.
 */
const MAY_REMEMBER: ReadonlySet<string> = new Set();

/** True when What goes up may offer "Do not ask again" for this feature, and a saved yes may count. */
export const mayRemember = (feature: string): boolean => MAY_REMEMBER.has(feature);
