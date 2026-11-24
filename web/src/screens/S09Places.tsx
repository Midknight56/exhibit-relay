import { useState } from 'preact/hooks';
import type { PlaceRecord, WorkspaceRecords } from '@shared/logic/records';
import { guarded } from '../app/core';
import { go } from '../app/route';
import { addPlace, assignPlace, reparentPlace } from '../logic/registerActions';
import { Button, Field, t } from '../ui/parts';

const placeError = new Set(['invalid_label', 'unknown_place', 'place_loop', 'revision_limit']);

function PlaceTree({ places }: { places: readonly PlaceRecord[] }) {
  const ids = new Set(places.map(({ id }) => id));
  const children = new Map<string | null, PlaceRecord[]>();
  for (const place of places) {
    const parent = place.parent_id && ids.has(place.parent_id) ? place.parent_id : null;
    const siblings = children.get(parent) ?? [];
    siblings.push(place);
    children.set(parent, siblings);
  }
  const seen = new Set<string>();
  const branch = (place: PlaceRecord) => {
    if (seen.has(place.id)) return null;
    seen.add(place.id);
    const nested = (children.get(place.id) ?? []).map(branch);
    return <li key={place.id}>
      <span class="register-wrap">{place.label}</span>
      {nested.some(Boolean) && <ul class="place-tree">{nested}</ul>}
    </li>;
  };
  const roots = (children.get(null) ?? []).map(branch);
  return <ul class="place-tree">{roots}{places.filter(({ id }) => !seen.has(id)).map(branch)}</ul>;
}

export function Places({ rows }: { rows: WorkspaceRecords }) {
  const { places, objects } = rows;
  const [label, setLabel] = useState('');
  const [parent, setParent] = useState('');
  const [objectId, setObject] = useState('');
  const [destination, setDestination] = useState('');
  const [placeId, setPlace] = useState('');
  const [nextParent, setNextParent] = useState('');
  const [addError, setAddError] = useState('');
  const [moveError, setMoveError] = useState('');
  const [treeError, setTreeError] = useState('');
  const [busy, setBusy] = useState(false);
  const options = places.map((row) => <option value={row.id} key={row.id}>{row.label}</option>);

  async function add() {
    if (busy) return;
    setBusy(true);
    setAddError('');
    try {
      const saved = await guarded(async () => {
        try { return await addPlace(label, parent || null); }
        catch (error) {
          if (!(error instanceof Error) || !placeError.has(error.message)) throw error;
          setAddError(t(`reason.${error.message}`));
        }
      });
      if (saved) setLabel('');
    } finally {
      setBusy(false);
    }
  }

  async function move(inTree: boolean) {
    if (busy) return;
    setBusy(true);
    const report = inTree ? setTreeError : setMoveError;
    report('');
    try {
      const result = await guarded(() => inTree ? reparentPlace(placeId, nextParent || null) : assignPlace(objectId, destination || null));
      if (result && !result.ok) report(t(`reason.${result.reason}`));
    } finally {
      setBusy(false);
    }
  }

  return <section class="stack" data-screen="S9">
    <h1 class="title">{t('locations.title')}</h1>
    <Button small class="backbtn" onClick={() => go('home')}>{t('common.back')}</Button>
    <section class="card stack-s">
      <h2 class="flush">{t('locations.tree')}</h2>
      {places.length ? <PlaceTree places={places} /> : <p class="flush">{t('locations.empty')}</p>}
    </section>
    <form class="card stack" onSubmit={(event) => { event.preventDefault(); void add(); }}>
      <Field id="place-label" label={t('locations.place_name')} error={addError}
        hint={[t('locations.room'), t('locations.shelf'), t('locations.box')].join(' · ')}>
        <input id="place-label" class="input" required value={label} onInput={(event) => setLabel(event.currentTarget.value)} />
      </Field>
      <Field id="place-parent" label={t('locations.parent_place')}>
        <select id="place-parent" class="input" value={parent} onChange={(event) => setParent(event.currentTarget.value)}>
          <option value="">{t('locations.room')}</option>
          {options}
        </select>
      </Field>
      <Button type="submit" disabled={busy} kind="main">{t('locations.add_place')}</Button>
    </form>
    {objects.length > 0 && <form class="card stack" onSubmit={(event) => { event.preventDefault(); void move(false); }}>
      <Field id="place-object" label={t('object.title')}>
        <select id="place-object" class="input" required value={objectId} onChange={(event) => {
          const id = event.currentTarget.value;
          setObject(id);
          setDestination(objects.find((row) => row.id === id)?.place_id ?? '');
        }}>
          <option value="">{t('register.filter')}</option>
          {objects.map((row) => <option key={row.id} value={row.id}>
            {t('duplicates.number_pair', { left: row.number, right: row.name })}
          </option>)}
        </select>
      </Field>
      <Field id="place-destination" label={t('locations.move_to')} error={moveError}>
        <select id="place-destination" class="input" value={destination} onChange={(event) => setDestination(event.currentTarget.value)}>
          <option value="">{t('object.no_location')}</option>
          {places.map((row) => <option value={row.id} key={row.id}>{row.label}</option>)}
        </select>
      </Field>
      <Button type="submit" disabled={busy || !objectId}>{t('locations.move')}</Button>
    </form>}
    {places.length > 0 && <details class="card">
      <summary>{t('locations.parent_place')}</summary>
      <form class="stack" onSubmit={(event) => { event.preventDefault(); void move(true); }}>
        <Field id="move-place" label={t('object.location')}>
          <select id="move-place" class="input" required value={placeId} onChange={(event) => {
            const id = event.currentTarget.value;
            setPlace(id);
            setNextParent(places.find((row) => row.id === id)?.parent_id ?? '');
          }}>
            <option value="">{t('register.filter')}</option>
            {places.map((row) => <option value={row.id} key={row.id}>{row.label}</option>)}
          </select>
        </Field>
        <Field id="move-place-parent" label={t('locations.parent_place')} error={treeError}>
          <select id="move-place-parent" class="input" value={nextParent} onChange={(event) => setNextParent(event.currentTarget.value)}>
            <option value="">{t('locations.room')}</option>
            {places.map((row) => <option value={row.id} key={row.id}>{row.label}</option>)}
          </select>
        </Field>
        <Button type="submit" disabled={busy || !placeId}>{t('locations.move')}</Button>
      </form>
    </details>}
  </section>;
}
