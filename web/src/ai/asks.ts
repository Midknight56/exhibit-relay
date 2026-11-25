/**
 * The only cloud send that may offer "Do not ask again": the model check, whose words are the app's own. Field finding,
 * the description draft and the batch compare ask every time, and so does any feature not named here.
 */
const MAY_REMEMBER: ReadonlySet<string> = new Set(['model_test']);

/** True when What goes up may offer "Do not ask again" for this feature, and a saved yes may count. */
export const mayRemember = (feature: string): boolean => MAY_REMEMBER.has(feature);
