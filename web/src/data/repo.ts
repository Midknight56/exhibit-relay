import { canonical, recordChange, writeTables, type Change } from './journal';
import type { OwnerStore, Tx } from './ownerStore';
import { childCollections, cloudBody, syncPath, validCloudRecord, type DomainRecord } from './schemas';
import { pulledRecord } from './domainPull';
import type { DomainRow, Tree, TreeRemote } from './syncRemote';
import type { CardRecord, HistoryRecord, ObjectRecord, PlaceRecord, SettingsRecord, WorkspaceRecords } from '@shared/logic/records';
import { appendHistory } from '@shared/logic/history';
import { removeDonorLines } from '@shared/logic/donorLines';
import { checkF2 } from '@shared/logic/aiChecks';
import { fieldMap } from '../logic/desk';
import settingsSchema from '@shared/schemas/settings.schema.json';

export interface Workspace extends Record<string, unknown> {
  id: string;
  schema_version: 1;
  name: string;
  revision: number;
  created_at: string;
  updated_at: string;
}

export interface JobDoc extends Record<string, unknown> {
  id: string;
  schema_version: 1;
  kind: string;
  state: 'queued' | 'running' | 'waiting_quota' | 'paused' | 'done' | 'failed' | 'cancelled';
  device_id: string;
  payload_ref: string;
  payload_bytes: number;
  attempts: number;
  model_index: number;
  next_try_at: string | null;
  last_error: string | null;
  created_at: string;
  updated_at: string;
}

export interface Snapshot { workspace: Workspace | null; jobs: JobDoc[]; register: WorkspaceRecords }
export const emptySnapshot: Snapshot = {
  workspace: null, jobs: [], register: { settings: [], cards: [], objects: [], places: [], history: [] },
};

export const workspacePath = (id: string) => 'workspaces/' + id;
const isWorkspace = (key: string) => /^workspaces\/[^/]+$/.test(key);
const draftPrefix = (workspace: string) => `draft:${workspace}/cards/`;
export const workspaceName = (name: string) => Array.from(name.trim()).slice(0, 60).join('');

export class WorkspaceExistsError extends Error {}
export class LoadError extends Error {
  constructor(readonly cause: unknown) { super('Saved workspace could not be read'); }
}

function registerRows(
  workspace: Workspace | null, rows: { key: string; value: unknown }[], local: { key: string; value: CardRecord }[],
): WorkspaceRecords {
  const path = workspace && workspacePath(workspace.id);
  const child = <T>(kind: string): T[] => path ? rows
    .filter(({ key }) => key.startsWith(`${path}/${kind}/`)).map(({ value }) => value as T) : [];
  const cards = new Map(child<CardRecord>('cards').map((card) => [card.id, card]));
  if (path) {
    for (const { key, value } of local) {
      if (key.startsWith(draftPrefix(path)) && cards.get(value.id)?.state !== 'approved') cards.set(value.id, value);
    }
  }
  return {
    settings: child<SettingsRecord>('settings'),
    cards: [...cards.values()].sort((a, b) => a.created_at.localeCompare(b.created_at) || a.id.localeCompare(b.id)),
    objects: child<ObjectRecord>('objects'), places: child<PlaceRecord>('places'), history: child<HistoryRecord>('history'),
  };
}

export function createRepo({ store, now = () => new Date().toISOString(), id = () => crypto.randomUUID(), onWrite }: {
  store: OwnerStore;
  now?: () => string;
  id?: () => string;
  onWrite?: () => void;
}) {
  let snapshot = emptySnapshot;
  let nextLoad = 0;
  let publishedLoad = 0;
  const subscribers = new Set<(value: Snapshot) => void>();

  const readRegister = () => Promise.all([store.all<Workspace | JobDoc>('records'), store.all<CardRecord>('private')]);

  async function load() {
    const request = ++nextLoad;
    try {
      const [records, local] = await readRegister();
      if (request < publishedLoad) return;
      const saved = records.find(({ key }) => isWorkspace(key));
      const workspace = saved?.value as Workspace | undefined;
      if (saved && !validCloudRecord(saved.key, cloudBody(saved.key, saved.value))) throw new Error('Invalid workspace record');
      const prefix = workspace ? workspacePath(workspace.id) + '/jobs/' : '';
      const jobs = workspace ? records.filter(({ key }) => key.startsWith(prefix)).map(({ value }) => value as JobDoc) : [];
      snapshot = { workspace: workspace ?? null, jobs, register: registerRows(workspace ?? null, records, local) };
      publishedLoad = request;
    } catch (error) {
      throw new LoadError(error);
    }
    for (const fn of subscribers) fn(snapshot);
  }

  const root = async (tx: Tx) => (await tx.keys('records')).find(isWorkspace);
  async function write<T>(fn: (tx: Tx) => Promise<T>) {
    const result = await store.tx([...writeTables], fn);
    await load();
    onWrite?.();
    return result;
  }

  async function savePull(
    workspace: Workspace, rows: DomainRow[], stillCurrent: () => boolean, baseline?: Map<string, string>, seq?: number,
  ) {
    const path = workspacePath(workspace.id);
    if (!validCloudRecord(path, workspace)) throw new Error('Invalid workspace record');
    const isChild = (key: string) => key.startsWith(path + '/') && !!syncPath(key)?.domain;
    for (const row of rows) {
      if (!isChild(row.path) || !validCloudRecord(row.path, row.value)) throw new Error('Invalid remote child');
    }
    await store.tx(['records', 'changes', 'meta'], async (tx) => {
      const current = await root(tx);
      if (!stillCurrent() || (current && current !== path) || (!current && baseline)) return;
      if (baseline && (await tx.get<number>('meta', 'seq')) !== seq) return;
      const waiting = new Set<string>();
      for (const key of await tx.keys('changes')) {
        const change = await tx.get<Change>('changes', key);
        if (change) waiting.add(change.path);
      }
      const existing = new Map<string, DomainRecord>();
      for (const key of await tx.keys('records')) {
        if (isChild(key)) existing.set(key, (await tx.get<DomainRecord>('records', key))!);
      }
      const unchanged = (key: string) => !waiting.has(key) &&
        (!baseline || baseline.get(key) === (existing.has(key) ? canonical(existing.get(key)) : undefined));
      const merged = new Map(existing);
      if (baseline) {
        const received = new Set(rows.map((row) => row.path));
        for (const key of baseline.keys()) {
          if (!received.has(key) && unchanged(key)) merged.delete(key);
        }
      }
      const updated = rows.filter(({ path }) => unchanged(path));
      for (const row of updated) merged.set(row.path, row.value);
      const filled = updated.map(({ path, value }) => ({ path, value: pulledRecord(path, value, existing.get(path), merged) }));
      if (!stillCurrent()) return;
      if (!current) tx.put('records', path, workspace);
      for (const key of existing.keys()) if (!merged.has(key)) tx.del('records', key);
      for (const row of filled) tx.put('records', row.path, row.value);
    });
    await load();
  }

  return {
    load,
    snap: () => snapshot,
    subscribe(fn: (value: Snapshot) => void) {
      subscribers.add(fn);
      return () => subscribers.delete(fn);
    },
    createWorkspace<T extends { name: string }>(fields: T, numbering?: { pattern: string }) {
      return write(async (tx) => {
        if (await root(tx)) throw new WorkspaceExistsError();
        const name = workspaceName(fields.name);
        if (!name) throw new Error('Workspace name is required');
        const timestamp = now();
        const workspace: Workspace = { ...fields, id: id(), schema_version: 1, name, revision: 1, created_at: timestamp, updated_at: timestamp };
        const path = workspacePath(workspace.id);
        await recordChange(store, tx, path, workspace);
        if (numbering) {
          const settings: SettingsRecord = {
            id: settingsSchema.properties.id.const as SettingsRecord['id'],
            pattern: numbering.pattern.trim(),
            created_at: timestamp, updated_at: timestamp, revision: 1,
          };
          await recordChange(store, tx, `${path}/settings/${settings.id}`, { ...settings });
        }
        return workspace;
      });
    },
    updateWorkspace<T extends { name: string }>(fields: T) {
      return write(async (tx) => {
        const path = await root(tx);
        if (!path) return;
        const name = workspaceName(fields.name);
        if (!name) throw new Error('Workspace name is required');
        const previous = (await tx.get<Workspace>('records', path))!;
        if (previous.revision >= 1_000_000) throw new Error('Workspace revision limit reached');
        const next = {
          ...previous, ...fields, id: previous.id, schema_version: previous.schema_version,
          name, revision: previous.revision + 1, created_at: previous.created_at, updated_at: now(),
        };
        await recordChange(store, tx, path, next);
        return next;
      });
    },
    deleteWorkspace() {
      return write(async (tx) => {
        const path = await root(tx);
        if (!path) return;
        const children = (await tx.keys('records')).filter((key) => key.startsWith(path + '/') && syncPath(key));
        for (const key of children.sort((a, b) => b.split('/').length - a.split('/').length)) {
          await recordChange(store, tx, key, null);
        }
        await recordChange(store, tx, path, null);
      });
    },
    putJob(job: JobDoc) {
      return write(async (tx) => {
        const path = await root(tx);
        if (path) await recordChange(store, tx, path + '/jobs/' + job.id, job);
      });
    },
    putDomainRecord(path: string, record: DomainRecord | null) {
      return write(async (tx) => {
        const workspace = await root(tx);
        if (!workspace || !path.startsWith(workspace + '/') || !syncPath(path)?.domain) {
          throw new Error('Invalid app record path');
        }
        await recordChange(store, tx, path, record);
      });
    },
    async registerRecords(): Promise<WorkspaceRecords> {
      const workspace = snapshot.workspace;
      const [rows, local] = await readRegister();
      return registerRows(workspace, rows, local);
    },
    async saveCard(input: Pick<CardRecord, 'transcript' | 'side' | 'photo_local_id' | 'donor_text'>) {
      const card = await store.tx(['records', 'private'], async (tx) => {
        const workspace = await root(tx);
        if (!workspace || !input.transcript.trim()) throw new Error('A workspace and card text are required');
        const at = now();
        const card: CardRecord = {
          ...input, id: id(), fields: fieldMap(() => ({ value: '', quote: '' })),
          donor_present: !!input.donor_text, state: 'read', model: null,
          at, created_at: at, updated_at: at, revision: 1,
        };
        if (!validCloudRecord(`${workspace}/cards/${card.id}`, cloudBody(`${workspace}/cards/${card.id}`, { ...card }))) {
          throw new Error('Invalid card');
        }
        tx.put('private', draftPrefix(workspace) + card.id, card);
        return card;
      });
      await load();
      return card;
    },
    async setCardDonorLines(cardId: string, lines: string | null) {
      const card = await store.tx(['records', 'private'], async (tx) => {
        const workspace = await root(tx);
        if (!workspace) return;
        const key = draftPrefix(workspace) + cardId;
        const remote = await tx.get<CardRecord>('records', `${workspace}/cards/${cardId}`);
        const previous = await tx.get<CardRecord>('private', key) ?? remote;
        if (!previous || remote?.state === 'approved') return;
        const next = { ...previous, donor_text: lines, donor_present: !!lines || previous.donor_present && !previous.donor_text };
        tx.put('private', key, next);
        return next;
      });
      await load();
      return card;
    },
    async approveCard(cardId: string, fields: CardRecord['fields'], donorPresent: boolean, source?: Pick<CardRecord, 'side' | 'model'>) {
      const object = await store.tx([...writeTables, 'private'], async (tx) => {
        const workspace = await root(tx);
        if (!workspace) return;
        const path = `${workspace}/cards/${cardId}`;
        const draftKey = draftPrefix(workspace) + cardId;
        const saved = await tx.get<CardRecord>('records', path);
        const card = await tx.get<CardRecord>('private', draftKey) ?? saved;
        if (!card || saved?.state === 'approved') return;
        const ids = await tx.keys('records');
        const objects = await Promise.all(ids.filter((key) => key.startsWith(`${workspace}/objects/`))
          .map((key) => tx.get<ObjectRecord>('records', key)));
        const previous = objects.find((object) => object?.card_ids.includes(cardId));
        const donor = card.donor_text ?? null;
        const transcript = removeDonorLines(card.transcript, donor);
        const checked = checkF2(fields, transcript);
        const approved = fieldMap((field) => fields[field].quote ? checked[field] : {
          value: removeDonorLines(fields[field].value, donor), quote: '',
        });
        const timestamp = now();
        const object: ObjectRecord = {
          id: previous?.id ?? id(),
          number: approved.number.value, name: approved.object_name.value,
          description: previous?.description_state === 'approved' ? previous.description : approved.description.value,
          description_state: previous?.description_state === 'approved' || approved.description.value ? 'approved' : 'none',
          status: 'approved', card_ids: previous?.card_ids ?? [cardId], place_id: previous?.place_id ?? null, unknowns: null,
          created_at: previous?.created_at ?? timestamp, updated_at: timestamp, revision: (previous?.revision ?? 0) + 1,
        };
        const version: CardRecord = {
          ...card, ...source, fields: approved, state: 'approved', donor_present: card.donor_present || donorPresent,
          updated_at: timestamp, revision: (saved?.revision ?? 0) + 1,
        };
        const savedHistory = await Promise.all(ids.filter((key) => key.startsWith(`${workspace}/history/`))
          .map(async (key) => (await tx.get<HistoryRecord>('records', key))!));
        const history = appendHistory(savedHistory, {
          id: id(), target: object.id, action: 'approve', old: previous?.status ?? '', new: object.status, at: timestamp,
        }).at(-1)!;
        await recordChange(store, tx, path, { ...version });
        await recordChange(store, tx, `${workspace}/objects/${object.id}`, { ...object });
        await recordChange(store, tx, `${workspace}/history/${history.id}`, { ...history });
        tx.del('private', draftKey);
        return object;
      });
      await load();
      if (object) onWrite?.();
      return object;
    },
    pullTree(tree: Tree, stillCurrent: () => boolean = () => true) {
      return savePull(tree.workspace, tree.children ?? [], stillCurrent);
    },
    async pullChildren(remote: TreeRemote, stillCurrent: () => boolean = () => true) {
      const workspace = snapshot.workspace;
      if (!workspace || !remote.children || !childCollections().length) return;
      const prefix = workspacePath(workspace.id) + '/';
      const baseline = await store.tx(['records', 'changes', 'meta'], async (tx) => {
        const rows = new Map<string, string>();
        for (const path of await tx.keys('records')) {
          if (path.startsWith(prefix) && syncPath(path)?.domain) rows.set(path, canonical(await tx.get('records', path)));
        }
        const pending = new Set<string>();
        for (const key of await tx.keys('changes')) {
          const change = await tx.get<Change>('changes', key);
          if (change) pending.add(change.path);
        }
        return { rows, pending, seq: await tx.get<number>('meta', 'seq') };
      });
      const rows = await remote.children(workspace.id);
      if (rows.length === 0 && remote.isFreshEmptyMemoryRemote?.()) return;
      // If anything was journaled during the read, retry on the next sync instead of applying an old snapshot.
      await savePull(workspace, rows.filter(({ path }) => !baseline.pending.has(path)), stillCurrent,
        new Map([...baseline.rows].filter(([path]) => !baseline.pending.has(path))), baseline.seq);
    },
  };
}

export type Repo = ReturnType<typeof createRepo>;
