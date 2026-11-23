import rules from '../rules/register_rules.json';
import type { HistoryRecord, ObjectRecord, PlaceRecord } from './records';

type Refusal = { ok: false; reason: 'unknown_place' | 'place_loop' | 'revision_limit' | 'invalid_label' };

export function moveObject(
  object: ObjectRecord,
  places: readonly Pick<PlaceRecord, 'id'>[],
  place_id: string | null,
  { id, at }: Pick<HistoryRecord, 'id' | 'at'>,
): { ok: true; object: ObjectRecord; history: HistoryRecord } | Refusal {
  if (place_id !== null && !places.some((place) => place.id === place_id)) {
    return { ok: false, reason: 'unknown_place' };
  }
  if (object.revision >= rules.object_revision_max.value) {
    return { ok: false, reason: 'revision_limit' };
  }
  return {
    ok: true,
    object: { ...object, place_id, updated_at: at, revision: object.revision + 1 },
    history: { id, target: object.id, action: 'move', old: object.place_id ?? '', new: place_id ?? '', at },
  };
}

export function movePlace(
  places: readonly PlaceRecord[],
  id: string,
  parent_id: string | null,
  at: string,
): { ok: true; place: PlaceRecord } | Refusal {
  const byId = new Map(places.map((place) => [place.id, place]));
  const place = byId.get(id);
  if (!place) return { ok: false, reason: 'unknown_place' };

  const visited = new Set([id]);
  for (let ancestor = parent_id; ancestor !== null;) {
    if (visited.has(ancestor)) return { ok: false, reason: 'place_loop' };
    visited.add(ancestor);
    const parent = byId.get(ancestor);
    if (!parent) return { ok: false, reason: 'unknown_place' };
    ancestor = parent.parent_id;
  }
  const labelLength = [...place.label].length;
  if (labelLength < rules.place_label_min.value || labelLength > rules.place_label_max.value) {
    return { ok: false, reason: 'invalid_label' };
  }
  if (place.revision >= rules.place_revision_max.value) return { ok: false, reason: 'revision_limit' };
  return { ok: true, place: { ...place, parent_id, updated_at: at, revision: place.revision + 1 } };
}
