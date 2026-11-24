import type { CardRecord } from '@shared/logic/records';
import type { OwnerStore } from './ownerStore';
import { blobBase64 } from './photos';
import { workspacePath, type Workspace } from './repo';
import { schemaGuard, syncPath, type DomainRecord } from './schemas';

type Row<T> = { key: string; value: T };
type Picture = { type: string; base64: string };
export interface RegisterCopy {
  records: Row<DomainRecord>[];
  drafts: Row<CardRecord>[];
  pictures: Row<Picture>[];
}

// Sixty card pictures averaging 1.5 MiB need 120 MiB after base64 encoding.
// Allow 128 MiB in all, including room for register rows and the copy header.
export const REGISTER_COPY_MAX_BYTES = 128 * 1024 * 1024;

const pictureKey = (id: string) => `picture:${id}`;
const imageType = (type: unknown): type is string => type === 'image/png' || type === 'image/jpeg';

export async function readRegisterCopy(store: OwnerStore, workspace: Workspace | null): Promise<RegisterCopy | undefined> {
  if (!workspace) return;
  const root = workspacePath(workspace.id);
  const { records, drafts, blobs } = await store.tx(['records', 'private', 'blobs'], async (tx) => {
    const recordKeys = (await tx.keys('records')).filter((key) => key.startsWith(root + '/') && syncPath(key)?.domain);
    const draftKeys = (await tx.keys('private')).filter((key) => key.startsWith(`draft:${root}/cards/`));
    const records = await Promise.all(recordKeys.map(async (key) => ({ key, value: (await tx.get<DomainRecord>('records', key))! })));
    const drafts = await Promise.all(draftKeys.map(async (key) => ({ key, value: (await tx.get<CardRecord>('private', key))! })));
    const photoIds = new Set([...records, ...drafts].map(({ value }) => value.photo_local_id));
    const blobs = await Promise.all([...photoIds].filter((id): id is string => typeof id === 'string')
      .map(async (id) => ({ key: pictureKey(id), value: await tx.get<Blob>('blobs', pictureKey(id)) })));
    return { records, drafts, blobs };
  });
  if (!records.length && !drafts.length) return;
  const pictures: Row<Picture>[] = [];
  let bytes = 0;
  for (const { key, value } of blobs) {
    if (!value) continue;
    bytes += Math.ceil(value.size / 3) * 4;
    if (bytes > REGISTER_COPY_MAX_BYTES) throw new RangeError('copy_size');
    pictures.push({ key, value: { type: value.type, base64: await blobBase64(value) } });
  }
  const byKey = <T>(a: Row<T>, b: Row<T>) => (a.key < b.key ? -1 : a.key > b.key ? 1 : 0);
  return { records: records.sort(byKey), drafts: drafts.sort(byKey), pictures: pictures.sort(byKey) };
}

function row(value: unknown): value is Row<unknown> {
  return !!value && typeof value === 'object' && Object.keys(value).length === 2 &&
    'key' in value && typeof value.key === 'string' && 'value' in value;
}

export function isRegisterCopy(value: unknown, workspace: Workspace | null): value is RegisterCopy {
  if (!workspace || !value || typeof value !== 'object' || Object.keys(value).length !== 3 ||
      !('records' in value) || !Array.isArray(value.records) ||
      !('drafts' in value) || !Array.isArray(value.drafts) ||
      !('pictures' in value) || !Array.isArray(value.pictures)) return false;
  const root = workspacePath(workspace.id) + '/';
  const keys = new Set<string>();
  const pictures = new Set<string>();
  for (const [entries, draft] of [[value.records, false], [value.drafts, true]] as const) {
    for (const entry of entries) {
      if (!row(entry) || keys.has(entry.key)) return false;
      const prefix = draft ? 'draft:' + root + 'cards/' : root;
      if (!entry.key.startsWith(prefix)) return false;
      const path = syncPath(draft ? entry.key.slice('draft:'.length) : entry.key);
      const saved = entry.value as DomainRecord | null;
      if (!path?.domain || saved?.id !== path.id || !schemaGuard.check(path.domain.schema, saved).ok ||
          (path.kind === 'cards' && draft === (saved.state === 'approved'))) return false;
      keys.add(entry.key);
      if (path.kind === 'cards' && typeof saved.photo_local_id === 'string') pictures.add(pictureKey(saved.photo_local_id));
    }
  }
  for (const entry of value.pictures) {
    if (!row(entry) || !pictures.has(entry.key) || !/^picture:[A-Za-z0-9_-]+$/.test(entry.key) || keys.has(entry.key)) return false;
    const image = entry.value as Picture | null;
    if (!image || typeof image !== 'object' || Object.keys(image).length !== 2 || !imageType(image.type) ||
        typeof image.base64 !== 'string' || !image.base64.length || image.base64.length % 4 !== 0 ||
        !/^[A-Za-z0-9+/]+={0,2}$/.test(image.base64)) return false;
    keys.add(entry.key);
  }
  return true;
}

export async function restoreRegisterCopy(store: OwnerStore, workspace: Workspace | null, madeOn: string, copy?: RegisterCopy) {
  await store.tx(['records', 'private', 'blobs', 'meta'], (tx) => {
    if (workspace) tx.put('records', workspacePath(workspace.id), workspace);
    for (const { key, value } of copy?.records ?? []) tx.put('records', key, value);
    for (const { key, value } of copy?.drafts ?? []) tx.put('private', key, value);
    for (const { key, value } of copy?.pictures ?? []) {
      const bytes = Uint8Array.from(atob(value.base64), (char) => char.charCodeAt(0));
      tx.put('blobs', key, new Blob([bytes], { type: value.type }));
    }
    tx.put('meta', 'kept_on', madeOn);
  });
}
