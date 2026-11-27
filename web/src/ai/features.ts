import { classifyError, plainAnswer, type CallInput, type FeatureSpec, type RunResult } from '@kit';
import { checkDeviceCardFields, checkDeviceDraft, checkF1, checkF4, type ApprovedFields, type BatchRecord } from '@shared/logic/aiChecks';
import { cloudBody } from '@shared/logic/cloudBody';
import { removeDonorLines } from '@shared/logic/donorLines';
import type { CardRecord } from '@shared/logic/records';
import picturePrompt from '@shared/prompts/f1_card_text.txt?raw';
import fieldsPrompt from '@shared/prompts/f2_fields.txt?raw';
import descriptionPrompt from '@shared/prompts/f4_description.txt?raw';
import pairsPrompt from '@shared/prompts/f5_pairs.txt?raw';
import { app, askUp, cardReviewOwner, checkedGate, cloudOpen, settleConsent } from '../app/core';
import { blobBase64 } from '../data/photos';
import { fieldMap, reviewFields } from '../logic/desk';

export type { FeatureSpec };
const intakeFeatures = [
  { id: 'f1_card_text', mode: 'ONLY_ON_DEVICE', deviceOnly: true, expectedInputs: ['text', 'image'], payloadKind: 'photo',
    modelListKey: 'cloud_models_light', output: 'json', schemaId: 'ai/f1_card_text.schema.json', prompt: picturePrompt },
  { id: 'f2_fields', mode: 'PREFER_ON_DEVICE', modelListKey: 'cloud_models_light', output: 'json',
    schemaId: 'ai/f2_fields.schema.json', deviceSalvage: true, prompt: fieldsPrompt },
  { id: 'f4_description', mode: 'PREFER_IN_CLOUD', modelListKey: 'cloud_models_heavy', output: 'json',
    schemaId: 'ai/f4_description.schema.json', deviceSalvage: true, prompt: descriptionPrompt },
  { id: 'f5_pairs', mode: 'ONLY_IN_CLOUD', modelListKey: 'cloud_models_heavy', output: 'json',
    schemaId: 'ai/f5_pairs.schema.json', prompt: pairsPrompt },
] as const satisfies readonly (FeatureSpec & { prompt: string })[];

export const features: FeatureSpec[] = [...intakeFeatures];

function promptFor(id: (typeof intakeFeatures)[number]['id']) {
  return intakeFeatures.find((feature) => feature.id === id)!.prompt.trim();
}

export const modelTest: FeatureSpec = {
  id: 'model_test',
  mode: 'ONLY_ON_DEVICE',
  modelListKey: 'cloud_models_light',
  output: 'text',
};

export async function readCardPicture(photo: Blob, signal?: AbortSignal) {
  const { router } = app.hybrid;
  const base64 = await blobBase64(photo);
  try {
    const answer = await router.run('f1_card_text', {
      prompt: promptFor('f1_card_text'), attachments: [{ mimeType: photo.type, base64, bytes: photo.size }],
    }, { signal });
    const checked = checkF1(answer.value);
    return checked ? { ...checked.proposal, side: answer.sourceReported ? answer.source : null } : null;
  } catch {
    return null;
  }
}

const fieldsInput = (transcript: string) => ({ prompt: promptFor('f2_fields').replace('{transcript}', () => transcript) });

export async function proposeCardFields(card: CardRecord, signal?: AbortSignal) {
  const { router, config, preview } = app.hybrid;
  const store = app.store;
  const owner = cardReviewOwner();
  const workspace = app.repo.snap().workspace?.id;
  const current = () => owner === cardReviewOwner() && workspace === app.repo.snap().workspace?.id && !signal?.aborted;
  const donor_text = card.donor_text ?? null;
  const transcript = removeDonorLines(card.transcript, donor_text);
  if (!transcript.trim()) return null;
  const input = fieldsInput(transcript);
  const origin = (answer: RunResult) => ({
    side: answer.sourceReported ? answer.source : null,
    model: answer.sourceReported ? answer.modelName : null,
  });
  const answer = await router.runChecked('f2_fields', input, { opts: { mode: 'ONLY_ON_DEVICE', signal } });
  if (!current()) return null;
  if (answer.ok) {
    const { checked, refused } = checkDeviceCardFields(answer.value, transcript,
      (answer.leftOut ?? []).map(entry => entry.path.split('/')[1] ?? ''));
    const fields = fieldMap(name => checked[name]);
    if (!refused.length && !Object.values(fields).some(field => field.value)) return null;
    return { fields, refused, donorPresent: checked.donor_present, ...origin(answer) };
  }
  if (!answer.failure || answer.failure === 'bad_output' || !app.signal.online() || !config.cloudEnabled()) return null;
  try {
    await preview.assertClean?.(input.prompt);
    const desc = router.describe('f2_fields', input, { mode: 'ONLY_IN_CLOUD' });
    if (await askUp({ ...desc, canRemember: false }) !== 'send') return null;
    await settleConsent();
    if (!current()) return null;
    if (store !== app.store) {
      const { cards } = await app.repo.registerRecords();
      const copied = cards.find(row => row.id === card.id);
      if (!copied || copied.state === 'approved' || copied.transcript !== card.transcript ||
          copied.donor_text !== card.donor_text) return null;
    }
    if (!current() || !app.signal.online() || !cloudOpen()) return null;
    const body = cloudBody('F2', { transcript: card.transcript, donor_text, consent: true });
    const cloud = await router.run('f2_fields', fieldsInput(body.transcript), {
      mode: 'ONLY_IN_CLOUD', consentGiven: true, signal,
    });
    return current() ? { ...reviewFields(cloud.value, transcript), ...origin(cloud) } : null;
  } catch {
    return null;
  }
}

/** The model's draft as plain words, before it is checked, shown and saved. */
function plainDraft(value: unknown) {
  const draft = (value as { draft?: unknown } | null)?.draft;
  return typeof draft === 'string' ? { ...(value as object), draft: plainAnswer(draft) } : value;
}

/** The checked draft with the side that answered, for its label ("unknown" when the SDK does not say). */
function checkedDraft(answer: RunResult, fields: ApprovedFields, device = false) {
  const checked = (device ? checkDeviceDraft : checkF4)(plainDraft(answer.value), fields);
  return 'draft' in checked ? { ...checked, side: answer.sourceReported ? answer.source : 'unknown' as const } : checked;
}

export async function draftDescription(approved: ApprovedFields, signal?: AbortSignal) {
  const { router, config, preview } = app.hybrid;
  const owner = app.store;
  const fields = cloudBody('F4', approved);
  const input = { prompt: promptFor('f4_description').replace('{fields}', () => JSON.stringify(fields)) };
  if (app.signal.online() && config.cloudEnabled()) {
    await preview.assertClean?.(input.prompt);
    const desc = router.describe('f4_description', input, { mode: 'ONLY_IN_CLOUD' });
    if (await askUp(desc) === 'send' && owner === app.store && !signal?.aborted && cloudOpen() && app.signal.online()) {
      try {
        const answer = await router.run('f4_description', input, { mode: 'ONLY_IN_CLOUD', consentGiven: true, signal });
        return owner === app.store ? checkedDraft(answer, fields) : null;
      } catch (error) {
        if (classifyError(error).kind !== 'rate_limited') return null;
      }
    }
  }
  const gate = await checkedGate();
  if (owner !== app.store || signal?.aborted) return null;
  if (gate.kind === 'downloadable' || gate.kind === 'downloading' || gate.kind === 'error') {
    return { model: gate.kind } as const;
  }
  try {
    const answer = await router.runChecked('f4_description', input, { opts: { mode: 'ONLY_ON_DEVICE', signal } });
    return answer.ok && owner === app.store && !signal?.aborted ? checkedDraft(answer, fields, true) : null;
  } catch {
    return null;
  }
}

export function pairBatch(records: readonly BatchRecord[]) {
  const limit = Math.floor(app.hybrid.config.number('batch_max'));
  const selected = records.slice(0, Math.max(0, limit));
  const body = cloudBody('F5', {
    records: selected.map((record, index) => ({ ...record, id: `Record_${index + 1}` })),
  });
  const localIds = new Map(body.records.map(({ id }, index) => [id, selected[index]!.id]));
  return {
    ...body, localIds, input: { prompt: promptFor('f5_pairs').replace('{records}', () => JSON.stringify(body.records)) },
  };
}
