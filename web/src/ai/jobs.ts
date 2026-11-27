import type { Job, JobHandler } from '@kit';
import { HybridError } from '@kit';
import { checkF5 } from '@shared/logic/aiChecks';
import { app, askUp, cloudOpen } from '../app/core';
import { sha256Hex } from '../data/journal';
import { jobDoc } from '../data/jobDoc';
import { pairBatch } from './features';

const pairFeature = 'f5_pairs';

async function approvedBatch(ids: readonly string[]) {
  const { objects } = await app.repo.registerRecords();
  const byId = new Map(objects.filter((object) => object.status === 'approved').map((object) => [object.id, object]));
  return pairBatch(ids.flatMap((id) => {
    const object = byId.get(id);
    return object ? [{ id, number: object.number, name: object.name, description: object.description }] : [];
  }));
}

function batchVersion({ localIds, input }: Awaited<ReturnType<typeof approvedBatch>>) {
  return sha256Hex(JSON.stringify([[...localIds.values()], input.prompt]));
}

export async function queuePairBatch(ids: readonly string[]) {
  const owner = app.store;
  const { queue, jobs, router, preview } = app.hybrid;
  const batch = await approvedBatch([...new Set(ids)]);
  const { records, input, localIds } = batch;
  if (records.length < 2 || owner !== app.store) return null;
  await preview.assertClean?.(input.prompt);
  const sourceVersion = await batchVersion(batch);
  const pending = (await jobs.list()).find((job) => job.sourceVersion === sourceVersion && job.kind === pairFeature &&
    ['waiting', 'waiting_quota', 'running'].includes(job.status));
  if (pending?.approved) return pending;
  const desc = router.describe(pairFeature, input, { mode: 'ONLY_IN_CLOUD' });
  const approved = app.signal.online() ? await askUp({ ...desc, canRemember: false }) === 'send' && cloudOpen() : false;
  if (owner !== app.store || (!approved && app.signal.online())) return null;
  if (pending) {
    if (approved) await jobs.update(pending.id, { approved });
    return pending;
  }
  const job = await queue.enqueue(pairFeature, pairFeature, { ids: [...localIds.values()] },
    { approved, private: true, bytes: desc.bytes, sourceVersion });
  await mirrorJob(job);
  return job;
}

const compareBatch: JobHandler = async (job, { payload, modelIndex }) => {
  if (!job.approved) throw new HybridError('declined', 'The batch still needs approval');
  const owner = app.store;
  const ids = (payload as { ids?: string[] } | null)?.ids;
  if (!ids) return null;
  const batch = await approvedBatch(ids);
  const { input, records, localIds } = batch;
  if (records.length < 2 || await batchVersion(batch) !== job.sourceVersion || owner !== app.store) return null;
  const answer = await app.hybrid.router.run('f5_pairs', input, { consentGiven: true, modelIndex, stepDown: false });
  if (owner !== app.store) return null;
  const { pairs } = checkF5(answer.value, records);
  return { pairs: pairs.map((pair) => ({ ...pair, a: localIds.get(pair.a)!, b: localIds.get(pair.b)! })) };
};

export function jobHandlers(): Record<string, JobHandler> {
  return { [pairFeature]: compareBatch };
}

async function jobDocumentId(id: string): Promise<string> {
  if (/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/.test(id)) return id;
  // The queue uses ULIDs. The journal and cloud job records use UUIDs.
  const hash = await sha256Hex(id);
  const variant = '89ab'[Number.parseInt(hash[16]!, 16) & 3];
  return `${hash.slice(0, 8)}-${hash.slice(8, 12)}-4${hash.slice(13, 16)}-${variant}${hash.slice(17, 20)}-${hash.slice(20, 32)}`;
}

export async function mirrorJob(job: Job) {
  if (!app.state.snap.workspace || job.deviceId !== app.state.prefs.device_id) return;
  const repo = app.repo;
  const id = await jobDocumentId(job.id);
  if (app.repo !== repo) return;
  const previous = repo.snap().jobs.find((row) => row.id === id);
  await repo.putJob(jobDoc(job, id, previous, job.deviceId, new Date(job.updatedAt).toISOString()));
}
