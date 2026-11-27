import { checkF4, checkF5, type ApprovedFields } from '@shared/logic/aiChecks';
import { exportCsv, importCsv, type CsvColumns } from '@shared/logic/csv';
import { duplicateGroups, keptPairs, unresolvedDuplicateGroups } from '@shared/logic/duplicates';
import { appendHistory } from '@shared/logic/history';
import { normalise } from '@shared/logic/numbers';
import { moveObject, movePlace } from '@shared/logic/places';
import type { CardRecord, HistoryRecord, ObjectRecord, PlaceRecord, WorkspaceRecords } from '@shared/logic/records';
import { exportJson, importJson } from '@shared/logic/roundTrip';
import rules from '@shared/rules/register_rules.json';
import { draftDescription } from '../ai/features';
import { app, kickSync } from '../app/core';
import { canonical, recordChange, writeTables } from '../data/journal';
import type { Tx } from '../data/ownerStore';
import { workspacePath } from '../data/repo';
import { cloudBody } from '../data/schemas';

type Stamp = Pick<HistoryRecord, 'id' | 'at'>;
const stamp = (): Stamp => ({ id: crypto.randomUUID(), at: new Date().toISOString() });
const ok = { ok: true } as const;
const refuse = (reason: string) => ({ ok: false, reason } as const);
export type Candidate = ReturnType<typeof checkF5>['pairs'][number];

function registerEdit<T>(edit: (ctx: ReturnType<typeof registerWriter>) => Promise<T>) {
  const { repo, store } = app;
  const workspace = repo.snap().workspace;
  if (!workspace) throw new Error('Missing workspace');
  const root = workspacePath(workspace.id);
  return store.tx([...writeTables, 'private'], async (tx) => {
    if (repo !== app.repo || !(await tx.get('records', root))) throw new Error('Workspace changed');
    return edit(registerWriter(tx, root, store));
  }).then(async (result) => {
    if (repo === app.repo) {
      await repo.load();
      void kickSync();
    }
    return result;
  });
}

function registerWriter(tx: Tx, root: string, store: typeof app.store) {
  const path = (kind: keyof WorkspaceRecords, id: string) => `${root}/${kind}/${id}`;
  const get = <K extends keyof WorkspaceRecords>(kind: K, id: string) =>
    tx.get<WorkspaceRecords[K][number]>('records', path(kind, id));
  const list = async <K extends keyof WorkspaceRecords>(kind: K) => {
    const prefix = path(kind, '');
    const keys = (await tx.keys('records')).filter((key) => key.startsWith(prefix));
    return Promise.all(keys.map(async (key) => (await get(kind, key.slice(prefix.length)))!));
  };
  const put = (kind: keyof WorkspaceRecords, row: WorkspaceRecords[keyof WorkspaceRecords][number]) =>
    recordChange(store, tx, path(kind, row.id), { ...row });
  return {
    get, list, put,
    removeObject: (id: string) => recordChange(store, tx, path('objects', id), null),
    putDraft: (card: CardRecord) => tx.put('private', `draft:${root}/cards/${card.id}`, card),
    async history(row: HistoryRecord) {
      await put('history', appendHistory(await list('history'), row).at(-1)!);
    },
  };
}

const update = (object: ObjectRecord, at: string, fields: Partial<ObjectRecord>): ObjectRecord =>
  ({ ...object, ...fields, updated_at: at, revision: object.revision + 1, unknowns: null });

function approvedFields(object: ObjectRecord, cards: readonly CardRecord[]): ApprovedFields {
  const approved = object.card_ids
    .map((id) => cards.find((card) => card.id === id && card.state === 'approved'))
    .filter((card) => card !== undefined);
  const field = (key: keyof ApprovedFields) => approved.find((card) => card.fields[key].value)?.fields[key].value ?? '';
  return {
    number: object.number, object_name: object.name,
    date_received: field('date_received'), location_note: field('location_note'),
    description: field('description') || (object.description_state === 'approved' ? object.description : ''),
  };
}

export async function requestDescription(id: string, signal?: AbortSignal) {
  const repo = app.repo;
  const { objects, cards } = await repo.registerRecords();
  const object = objects.find((row) => row.id === id && row.status === 'approved');
  if (!object || repo !== app.repo || signal?.aborted) return { reason: 'invalid_answer' } as const;
  const fields = approvedFields(object, cards);
  const checked = await draftDescription(fields, signal);
  if (!checked || repo !== app.repo || signal?.aborted) return { reason: 'invalid_answer' } as const;
  return 'draft' in checked ? {
    ...checked, fields, previousDescription: object.description, previousState: object.description_state,
  } : checked;
}

type Draft = Extract<Awaited<ReturnType<typeof requestDescription>>, { draft: string }>;

export function approveDescription(id: string, draft: Draft | { text: string; revision: number }) {
  return registerEdit(async (db) => {
    const object = await db.get('objects', id);
    if (!object || object.status !== 'approved') return refuse('err.save');
    if (object.revision >= rules.object_revision_max.value) return refuse('reason.revision_limit');
    let description: string;
    if ('text' in draft) {
      if (object.revision !== draft.revision) return refuse('err.save');
      description = draft.text.trim();
      if (!description) return refuse('err.save');
      if ([...description].length > rules.object_description_max.value) return refuse('reason.description_too_long');
    } else {
      if (object.description !== draft.previousDescription || object.description_state !== draft.previousState) {
        return refuse('err.save');
      }
      const fields = approvedFields(object, await db.list('cards'));
      if (canonical(fields) !== canonical(draft.fields)) return refuse('reason.invalid_answer');
      const checked = checkF4({ draft: draft.draft }, fields);
      if ('reason' in checked) return refuse(`reason.${checked.reason}`);
      description = checked.draft;
    }
    const change = stamp();
    await db.put('objects', update(object, change.at, { description, description_state: 'approved' }));
    await db.history({ ...change, target: id, action: 'approve_description', old: object.description, new: description });
    return ok;
  });
}

export function approveObject(id: string) {
  return registerEdit(async (db) => {
    const object = await db.get('objects', id);
    if (!object || object.status === 'approved') return refuse('err.save');
    if (object.revision >= rules.object_revision_max.value) return refuse('reason.revision_limit');
    const change = stamp();
    await db.put('objects', update(object, change.at, { status: 'approved' }));
    await db.history({ ...change, target: id, action: 'approve', old: object.status, new: 'approved' });
    return ok;
  });
}

export function linkCard(id: string, cardId: string) {
  return registerEdit(async (db) => {
    const object = await db.get('objects', id);
    const card = await db.get('cards', cardId);
    if (!object || card?.state !== 'approved' || object.card_ids.includes(cardId)) return refuse('err.save');
    if (object.revision >= rules.object_revision_max.value) return refuse('reason.revision_limit');
    if (object.card_ids.length >= rules.object_card_ids_max.value) return refuse('err.save');
    const change = stamp();
    await db.put('objects', update(object, change.at, { card_ids: [...object.card_ids, cardId] }));
    await db.history({ ...change, target: id, action: 'link_card', old: '', new: cardId });
    return ok;
  });
}

export function duplicateReview(
  objects: readonly ObjectRecord[], candidates: readonly Candidate[], history: readonly HistoryRecord[] = [],
) {
  const isKept = keptPairs(history);
  const ids = new Set(objects.map(({ id }) => id));
  return {
    groups: unresolvedDuplicateGroups(objects, isKept),
    candidates: candidates.filter(({ a, b }) => ids.has(a) && ids.has(b) && !isKept(a, b)),
  };
}

export function returnedCandidates(objects: readonly ObjectRecord[], results: readonly unknown[]) {
  const approved = new Map(objects.filter(({ status }) => status === 'approved').map((object) => [object.id, object]));
  const seen = new Set<string>();
  return results.flatMap((result) => {
    const pairs = (result as { pairs?: Candidate[] } | null)?.pairs;
    if (!Array.isArray(pairs)) return [];
    return pairs.flatMap((pair) => {
      const a = approved.get(pair?.a);
      const b = approved.get(pair?.b);
      if (!a || !b) return [];
      const key = [a.id, b.id].sort().join('/');
      if (seen.has(key)) return [];
      const { pairs: checked } = checkF5({ pairs: [{ a: pair.a, b: pair.b, quote_a: pair.quote_a, quote_b: pair.quote_b, why: pair.why }] }, [a, b]);
      if (checked.length) seen.add(key);
      return checked;
    });
  });
}

export type DuplicateAction = 'keep' | 'merge' | 'renumber';

export function resolveDuplicate(
  leftId: string, rightId: string, action: DuplicateAction, number = '', groupIds: readonly string[] = [],
) {
  return registerEdit(async (db) => {
    const left = await db.get('objects', leftId);
    const right = await db.get('objects', rightId);
    if (!left || !right || left.id === right.id) return refuse('err.save');
    const change = stamp();
    if (action === 'renumber') {
      const typed = number.trim();
      if (!typed) return refuse('reason.missing_number');
      if ([...typed].length > rules.object_number_max.value) return refuse('reason.number_too_long');
      const key = normalise(typed);
      if ((await db.list('objects')).some((row) => row.id !== right.id && normalise(row.number) === key)) {
        return refuse('duplicates.exact');
      }
      if (right.revision >= rules.object_revision_max.value) return refuse('reason.revision_limit');
      await db.put('objects', update(right, change.at, { number: typed }));
      await db.history({ ...change, target: right.id, action, old: right.number, new: typed });
    } else {
      if (action === 'merge') {
        const card_ids = [...new Set([...left.card_ids, ...right.card_ids])];
        if (card_ids.length > rules.object_card_ids_max.value) return refuse('err.save');
        if (left.revision >= rules.object_revision_max.value) return refuse('reason.revision_limit');
        const description = left.description ? left : right;
        await db.put('objects', update(left, change.at, {
          card_ids, place_id: left.place_id ?? right.place_id,
          description: description.description, description_state: description.description_state,
        }));
        await db.removeObject(right.id);
      }
      if (action === 'keep' && groupIds.length > 2) {
        const ids = [...new Set(groupIds)].sort();
        const rows = await db.list('objects');
        const matches = new Set(rows.filter((row) => normalise(row.number) === normalise(left.number)).map(({ id }) => id));
        if (ids.some((id) => !matches.has(id))) return refuse('err.save');
        const members = ids.join(',');
        if (members.length > rules.history_new_max.value) return refuse('err.save');
        await db.history({ ...change, target: ids[0]!, action, old: '', new: members });
      } else {
        await db.history({ ...change, target: left.id, action, old: right.id, new: action === 'merge' ? left.id : right.id });
      }
    }
    return ok;
  });
}

export function addPlace(label: string, parent: string | null) {
  return registerEdit(async (db) => {
    const change = stamp();
    const newPlace: PlaceRecord = {
      id: crypto.randomUUID(), label: label.trim(), parent_id: null, revision: 0,
      created_at: change.at, updated_at: change.at,
    };
    const result = movePlace([...(await db.list('places')), newPlace], newPlace.id, parent, change.at);
    if (!result.ok) throw new Error(result.reason);
    await db.put('places', result.place);
    await db.history({ ...change, target: result.place.id, action: 'add_place', old: '', new: result.place.label });
    return result.place;
  });
}

export function reparentPlace(id: string, parent: string | null) {
  return registerEdit(async (db) => {
    const places = await db.list('places');
    const change = stamp();
    const result = movePlace(places, id, parent, change.at);
    if (!result.ok) return result;
    await db.put('places', result.place);
    await db.history({ ...change, target: id, action: 'move', old: places.find((row) => row.id === id)?.parent_id ?? '', new: parent ?? '' });
    return ok;
  });
}

export function assignPlace(id: string, place: string | null) {
  return registerEdit(async (db) => {
    const object = await db.get('objects', id);
    if (!object) return { ok: false, reason: 'unknown_place' } as const;
    const result = moveObject(object, await db.list('places'), place, stamp());
    if (!result.ok) return result;
    await db.put('objects', result.object);
    await db.history(result.history);
    return ok;
  });
}

export async function previewRegisterCsv(csv: string, columns: CsvColumns) {
  return importCsv(csv, columns, (await app.repo.registerRecords()).places);
}

export function importRegisterCsv(csv: string, columns: CsvColumns) {
  return registerEdit(async (db) => {
    const result = importCsv(csv, columns, await db.list('places'));
    const at = stamp().at;
    const existing = await db.list('objects');
    const imported: ObjectRecord[] = result.good.map((row) => ({
      ...row, id: crypto.randomUUID(), status: 'reviewed', description_state: row.description ? 'approved' : 'none',
      card_ids: [], unknowns: null, created_at: at, updated_at: at, revision: 1,
    }));
    const grouped = new Set(duplicateGroups([...existing, ...imported]).flatMap(({ object_ids }) => object_ids));
    const history = await db.list('history');
    for (const object of imported) {
      await db.put('objects', object);
      const change = { id: crypto.randomUUID(), at, target: object.id, action: 'import', old: '', new: object.number };
      await db.put('history', appendHistory(history, change).at(-1)!);
    }
    return { ...result, joined: imported.filter(({ id }) => grouped.has(id)).length };
  });
}

export async function csvForRegister() {
  const { objects, places } = await app.repo.registerRecords();
  return exportCsv(objects, places);
}

export async function jsonForRegister() {
  const repo = app.repo;
  const workspace = repo.snap().workspace;
  const rows = await repo.registerRecords();
  const cards = workspace ? rows.cards.map((card) =>
    cloudBody(`${workspacePath(workspace.id)}/cards/${card.id}`, { ...card }) as unknown as CardRecord) : [];
  return exportJson({ ...rows, cards });
}

export function openRegisterJson(json: string) {
  const rows = importJson(json);
  return registerEdit(async (db) => {
    for (const kind of ['settings', 'cards', 'objects', 'places', 'history'] as const) {
      for (const row of rows[kind]) {
        const saved = await db.get(kind, row.id);
        if (saved && canonical(saved) === canonical(row)) continue;
        if (saved) throw new Error('Record id already exists');
        if (kind === 'cards' && (row as CardRecord).state !== 'approved') db.putDraft(row as CardRecord);
        else await db.put(kind, row);
      }
    }
  });
}
