import { useEffect, useState } from 'preact/hooks';
import rules from '@shared/rules/register_rules.json';
import type { ObjectRecord, WorkspaceRecords } from '@shared/logic/records';
import { ReadModelNotice } from '../ui/modelCard';
import { app, guarded, useApp } from '../app/core';
import { cardRoute, deskRoutes, go, sourceRoute } from '../app/route';
import { approveDescription, approveObject, linkCard, requestDescription } from '../logic/registerActions';
import { SourceChip, Button, Field, Reading, StatusPill, t, Select } from '../ui/parts';
import { ScreenHead } from '../ui/frame';
import { useFitLine } from '../ui/fit';

/** The number on a manila tag with its string ring (er.css). The whole tag starts at the content edge. */
export function RecordTag({ number, duplicate = false }: { number: string; duplicate?: boolean }) {
  // A number never loses a digit: on a narrow screen with large text its type steps down until it fits its tag.
  const fit = useFitLine<HTMLSpanElement>();
  return <span class={`record-tag${duplicate ? ' dup' : ''}`}>
    <span aria-hidden="true" class="record-tag-ring" />
    <span class="record-tag-paper">
      <span aria-hidden="true" class="record-tag-dot" />
      <span class="record-tag-num" ref={fit}>{t('object.number_tag', { number })}</span>
    </span>
  </span>;
}

/** A tag with the object name under it; the name starts where the number starts. */
export function TaggedName({ number, name, duplicate = false, heading = false }: { number: string; name: string; duplicate?: boolean; heading?: boolean }) {
  return <span class="tagged">
    <RecordTag number={number} duplicate={duplicate} />
    {heading ? <h2 class="flush record-tag-name">{name}</h2> : <span class="record-tag-name">{name}</span>}
  </span>;
}

export function ObjectScreen({ id, rows }: { id?: string; rows: WorkspaceRecords }) {
  const object = rows.objects.find((row) => row.id === id);
  return <section class="stack" data-screen="S6">
    <ScreenHead title={t('object.title')} back={() => go(deskRoutes.register)} />
    {object ? <ObjectDetails key={object.id} object={object} rows={rows} /> : <p>{t('object.empty')}</p>}
  </section>;
}

function ObjectDetails({ object, rows }: { object: ObjectRecord; rows: WorkspaceRecords }) {
  const { gate } = useApp();
  const modelUnavailable = gate.kind === 'unavailable' || gate.kind === 'no_api';
  const { id, number, name, status, description, description_state } = object;
  const [call, setCall] = useState<AbortController>();
  const [proposal, setProposal] = useState<Awaited<ReturnType<typeof requestDescription>>>();
  const [busy, setBusy] = useState(false);
  const [cardId, setCardId] = useState('');
  const [error, setError] = useState('');
  const [typed, setTyped] = useState<{ text: string; revision: number }>();
  const checkFailed = gate.kind === 'error' && gate.reason === 'check_failed';
  const showCheckFailed = checkFailed && !!proposal && ('reason' in proposal || 'model' in proposal);
  const place = rows.places.find((row) => row.id === object.place_id);
  const linked = rows.cards.filter((card) => object.card_ids.includes(card.id));
  const available = rows.cards.filter((card) => card.state === 'approved' && !object.card_ids.includes(card.id));
  const draft = proposal && 'draft' in proposal && proposal.revision === object.revision ? proposal : undefined;
  useEffect(() => () => call?.abort(), [call]);

  async function request() {
    const next = new AbortController();
    setProposal(undefined);
    setError('');
    setCall(next);
    const result = await guarded(() => requestDescription(id, next.signal));
    if (next.signal.aborted) return;
    setProposal(result);
    setCall(undefined);
  }

  async function save(action: () => ReturnType<typeof approveObject>) {
    setBusy(true);
    setError('');
    try {
      const result = await guarded(action);
      if (result?.ok) {
        setCardId('');
        setProposal(undefined);
        setTyped(undefined);
      } else if (result) setError(result.reason);
    } finally {
      setBusy(false);
    }
  }

  return <>
    <article class="card stack register-wrap">
      <TaggedName number={number} name={name} heading />
      <div>{t('object.status')} <StatusPill tone={status === 'approved' ? 'ok' : 'plain'}>{t(`object.${status}`)}</StatusPill></div>
      <div>{t('object.location')} <strong>{place?.label ?? t('object.no_location')}</strong></div>
      {description && <div>
        <strong>{t('field.description')}</strong>
        {description_state === 'draft' && <span class="chip wait">{t('object.draft')}</span>}
        <p class="flush">{description}</p>
      </div>}
      <div class="row-btns">
        <Button onClick={() => go(sourceRoute(id))}>{t('object.view_source')}</Button>
        <Button onClick={() => go(`${deskRoutes.history}?record=${encodeURIComponent(id)}`)}>{t('history.title')}</Button>
        {status === 'approved'
          ? <Button disabled={!!call || busy} onClick={() => void request()}>{t('object.draft_description')}</Button>
          : <Button kind="main" disabled={busy} onClick={() => void save(() => approveObject(id))}>{t('object.approve')}</Button>}
      </div>
      {call && <Reading word="writing" onStop={() => { call.abort(); setCall(undefined); }} />}
      {(showCheckFailed || proposal && 'model' in proposal && !modelUnavailable) &&
        <ReadModelNotice gate={gate} onGet={() => { if (gate.kind === 'error') void app.hybrid.gate.refresh(); else void app.hybrid.gate.get(); }} />}
      {showCheckFailed && !typed && <Button onClick={() => setTyped({ text: description, revision: object.revision })}>{t('gate.type_it')}</Button>}
      {typed && <form class="stack-s" onSubmit={(event) => { event.preventDefault(); void save(() => approveDescription(id, typed)); }}>
        <Field id="typed-description" label={t('field.description')}>
          <textarea id="typed-description" class="input" maxLength={rules.object_description_max.value} value={typed.text}
            onInput={(event) => setTyped({ ...typed, text: event.currentTarget.value })} />
        </Field>
        <Button type="submit" kind="main" disabled={busy || !typed.text.trim()}>{t('common.save')}</Button>
        <Button onClick={() => setTyped(undefined)}>{t('common.cancel')}</Button>
      </form>}
      {proposal && !showCheckFailed && ('reason' in proposal || 'model' in proposal && modelUnavailable) &&
        <p role="alert" class="err flush">{t(`reason.${'reason' in proposal ? proposal.reason : 'invalid_answer'}`)}</p>}
      {draft && <div class="card stack-s">
        <div class="row-line wrap"><span class="chip wait">{t('object.draft')}</span><SourceChip source={draft.side} /></div>
        <p class="flush">{draft.draft}</p>
        <Button kind="main" disabled={busy} onClick={() => void save(() => approveDescription(id, draft))}>{t('object.approve')}</Button>
      </div>}
      {error && <p role="alert" class="err flush">{t(error)}</p>}
    </article>
    <section class="stack">
      <h2 class="flush">{t('object.links')}</h2>
      {linked.length ? <ul class="list">{linked.map((card) => <li key={card.id} class="card stack-s">
        <strong>{card.fields.object_name.value || card.fields.number.value || t('card_review.title')}</strong>
        <Button onClick={() => go(cardRoute(card.id))}>{t('source.open_card')}</Button>
      </li>)}</ul> : <p class="flush">{t('object.no_links')}</p>}
      {available.length > 0 && <form class="card stack" onSubmit={(event) => {
        event.preventDefault();
        if (cardId && !busy) void save(() => linkCard(id, cardId));
      }}>
        <Field id="link-card" label={t('card_review.title')}>
          <Select id="link-card" required value={cardId} onChange={(event) => setCardId(event.currentTarget.value)}>
            <option value="">{t('register.filter')}</option>
            {available.map((card) => <option key={card.id} value={card.id}>
              {t('duplicates.number_pair', { left: card.fields.number.value, right: card.fields.object_name.value })}
            </option>)}
          </Select>
        </Field>
        <Button type="submit" disabled={!cardId || busy}>{t('object.link_card')}</Button>
      </form>}
    </section>
  </>;
}
