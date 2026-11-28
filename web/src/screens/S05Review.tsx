import type { ComponentChildren } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import type { CardRecord, ObjectRecord, WorkspaceRecords } from '@shared/logic/records';
import objectSchema from '@shared/schemas/object.schema.json';
import enums from '@shared/schemas/domain_enums.json';
import { checkF2 } from '@shared/logic/aiChecks';
import { removeDonorLines } from '@shared/logic/donorLines';
import { ReadModelNotice } from '../ui/modelCard';
import { proposeCardFields } from '../ai/features';
import { app, cardReviewOwner, guarded, useApp } from '../app/core';
import { cardRoute, go, sourceRoute } from '../app/route';
import { usePhotoUrl } from '../data/registerView';
import { cardFields, type FieldName, lineBreaks, transcriptLines } from '../logic/desk';
import { Button, Field, Reading, SourceChip, t } from '../ui/parts';
import { useMedia } from '../ui/theme';
import { Icon, ScreenHead } from '../ui/frame';

function MarkedTranscript({ text, fields, donor }: { text: string; fields: CardRecord['fields']; donor: string[] }) {
  const ranges: [number, number][] = [];
  for (const { quote } of Object.values(fields)) {
    if (!quote) continue;
    for (let index = text.indexOf(quote); index !== -1; index = text.indexOf(quote, index + quote.length)) {
      ranges.push([index, index + quote.length]);
    }
  }
  const merged: [number, number][] = [];
  for (const [start, end] of ranges.sort((a, b) => a[0] - b[0])) {
    const last = merged.at(-1);
    if (last && last[1] > start) last[1] = Math.max(last[1], end);
    else merged.push([start, end]);
  }
  // The card text as an index card: one ruled line per card line, the words a field came from marked, and a donor line
  // tinted with a lock (it stays on this device).
  const lines: Array<[number, number]> = [];
  let at = 0;
  for (const m of text.matchAll(lineBreaks)) {
    lines.push([at, m.index]);
    at = m.index + m[0].length;
  }
  lines.push([at, text.length]);
  return <div class="index-card">{lines.map(([start, end]) => {
    const line = text.slice(start, end);
    const isDonor = line.trim() !== '' && donor.includes(line);
    const parts: ComponentChildren[] = [];
    let pos = start;
    for (const [from, to] of merged) {
      const a = Math.max(from, start);
      const b = Math.min(to, end);
      if (a >= b) continue;
      if (a > pos) parts.push(text.slice(pos, a));
      parts.push(<mark key={a} class="index-mark">{text.slice(a, b)}</mark>);
      pos = b;
    }
    if (pos < end) parts.push(text.slice(pos, end));
    return <p key={start} class={`index-line${isDonor ? ' donor' : ''}`} data-donor={isDonor ? '' : undefined}>
      {parts}{isDonor && <span aria-hidden="true" class="lock-mark" />}
    </p>;
  })}</div>;
}

export function Review({ id, rows }: { id?: string; rows: WorkspaceRecords }) {
  const card = rows.cards.find((row) => row.id === id);
  if (card) {
    const index = rows.cards.indexOf(card);
    const object = rows.objects.find((row) => row.card_ids.includes(card.id));
    return <ReviewCard key={`${cardReviewOwner().ownerKey}:${card.id}`} card={card} object={object}
      previous={rows.cards[index - 1]?.id} next={rows.cards[index + 1]?.id} />;
  }
  const waiting = rows.cards.filter((row) => row.state !== 'approved');
  return (
    <section data-screen="S5" class="stack">
      <ScreenHead title={t('card_review.title')} />
      {waiting.length === 0 ? <p>{t('card_review.empty')}</p> : (
        <ul class="list">
          {waiting.map((row) => <li key={row.id}>
            <button class="rowlink" onClick={() => go(cardRoute(row.id))}>
              <span class="grow">{row.fields.number.value || transcriptLines(row.transcript.trim())[0]}</span>
            </button>
          </li>)}
        </ul>
      )}
    </section>
  );
}

function ReviewCard({ card, object, previous, next }: {
  card: CardRecord; object?: ObjectRecord; previous?: string; next?: string;
}) {
  const wide = useMedia('wide');
  const photo = usePhotoUrl(card.photo_local_id);
  const running = useRef<AbortController | undefined>(undefined);
  const writing = useRef(false);
  const [busy, setBusy] = useState(false);
  const [marking, setMarking] = useState(false);
  const [fields, setFields] = useState(card.fields);
  const [confirmations, setConfirmations] = useState<FieldName[]>([]);
  const [edits, setEdits] = useState<FieldName[]>([]);
  const [refused, setRefused] = useState<FieldName[]>([]);
  const [failed, setFailed] = useState(false);
  const [proposal, setProposal] = useState<Awaited<ReturnType<typeof proposeCardFields>>>(null);
  const approved = card.state === 'approved';
  const lines = transcriptLines(card.transcript);
  const marked = card.donor_text ? transcriptLines(card.donor_text) : [];
  const numberLength = [...fields.number.value.trim()].length;
  const nameLength = [...fields.object_name.value.trim()].length;
  const numberError = numberLength > objectSchema.properties.number.maxLength ? t('reason.number_too_long') : undefined;
  const nameError = nameLength > objectSchema.properties.name.maxLength ? t('reason.name_too_long') : undefined;

  useEffect(() => {
    // Focus the screen title (ScreenHead draws it): a keyboard user starts at the top of the card.
    const heading = document.querySelector<HTMLElement>('[data-screen="S5"] [data-head-title]');
    heading?.setAttribute('tabindex', '-1');
    heading?.focus();
    return () => running.current?.abort();
  }, []);
  useEffect(() => {
    const move = (event: KeyboardEvent) => {
      if (event.altKey || event.ctrlKey || event.metaKey || event.shiftKey || event.defaultPrevented ||
          writing.current || document.querySelector('.shell[inert]')) return;
      const dest = event.key === 'ArrowLeft' ? previous : event.key === 'ArrowRight' ? next : undefined;
      if (!dest) return;
      const target = event.target;
      if (target instanceof HTMLInputElement && target.type === 'text' && !target.readOnly) return;
      event.preventDefault();
      go(cardRoute(dest));
    };
    window.addEventListener('keydown', move);
    return () => window.removeEventListener('keydown', move);
  }, [previous, next]);

  async function suggest() {
    if (writing.current || running.current || approved) return;
    const ctl = new AbortController();
    running.current = ctl;
    setBusy(true);
    try {
      const answer = await proposeCardFields(card, ctl.signal);
      if (ctl.signal.aborted) return;
      setFailed(!answer);
      if (!answer) return;
      setProposal(answer);
      setFields((old) => ({ ...answer.fields, ...Object.fromEntries([...new Set([...edits, ...confirmations])]
        .map((key) => [key, old[key]])) }));
    } finally {
      running.current = undefined;
      if (!ctl.signal.aborted) setBusy(false);
    }
  }

  function edit(field: FieldName, value: string) {
    // A typed value keeps the card words it came from: the same text, unless the field already quotes other card words
    // (a date typed as 2026-11-20 for "20 November 2026"). Approve checks it against the card, as on Android.
    setFields((current) => {
      const old = current[field];
      return { ...current, [field]: { value, quote: old.quote && old.quote !== old.value ? old.quote : value } };
    });
    setEdits((current) => current.includes(field) ? current : [...current, field]);
    setConfirmations((current) => current.filter((key) => key !== field));
    setRefused((current) => current.filter((key) => key !== field));
  }

  function confirm(field: FieldName) {
    if (approved || busy || confirmations.includes(field)) return;
    if ((field === 'number' && numberError) || (field === 'object_name' && nameError)) return;
    setConfirmations((current) => [...current, field]);
    app.telemetry.log('field_approve');
  }

  async function mark(line: string, on: boolean) {
    if (writing.current || busy) return;
    writing.current = true;
    setBusy(true);
    try {
      const selected = on ? [...marked, line] : marked.filter((value) => value !== line);
      const saved = await guarded(() => app.repo.setCardDonorLines(card.id, selected.join('\n') || null));
      if (!saved) return;
      setProposal(null);
      setFields(card.fields);
      setConfirmations([]);
      setEdits([]);
      setRefused([]);
      app.telemetry.log('donor_line_mark');
    } finally {
      writing.current = false;
      setBusy(false);
    }
  }

  async function approve() {
    if (writing.current || busy || approved || !numberLength || !nameLength || numberError || nameError) return;
    const checked = checkF2(fields, removeDonorLines(card.transcript, card.donor_text ?? null));
    const notOnCard = cardFields.filter((field) => fields[field].value.trim() && !checked[field].value);
    if (notOnCard.length) {
      setRefused(notOnCard);
      setConfirmations((current) => current.filter((field) => !notOnCard.includes(field)));
      return;
    }
    writing.current = true;
    setBusy(true);
    const source = proposal?.side === 'cloud' || proposal?.side === 'device'
      ? { side: proposal.side, model: proposal.model } as const : undefined;
    try {
      const saved = await guarded(() => app.repo.approveCard(card.id, fields, !!proposal?.donorPresent, source));
      if (saved) app.telemetry.log('object_approve');
    } finally {
      writing.current = false;
      setBusy(false);
    }
  }

  const shown = approved ? card.fields : fields;
  return (
    <section data-screen="S5" class="stack">
      <ScreenHead title={t('card_review.title')} />
      {(previous || next) && <div class="row-btns">
        <Button disabled={!previous || writing.current} onClick={() => previous && go(cardRoute(previous))}>{t('common.back')}</Button>
        <Button disabled={!next || writing.current} onClick={() => next && go(cardRoute(next))}>{t('common.next')}</Button>
      </div>}
      <div class={wide ? 'two' : 'stack'}>
        <div class="card">
          <h2 class="section-label">{t('card_review.picture')}</h2>
          {photo ? <img class="crop-preview" src={photo} alt={t('card_review.picture')} /> : <p>{t('card_review.no_picture')}</p>}
        </div>
        <div class="stack">
          <div class="card">
            <h2 class="section-label">{t('card_review.transcript')}</h2>
            <MarkedTranscript text={card.transcript} fields={shown} donor={marked} />
            {!approved && <Button aria-expanded={marking} onClick={() => setMarking(!marking)}>{t('card_review.mark_donor_line')}</Button>}
            {!approved && marking && <div class="stack">
              {lines.map((line, index) => line.trim() && <label key={index} class="check">
                <input type="checkbox" checked={marked.includes(line)} disabled={busy}
                  onChange={(e) => void mark(line, e.currentTarget.checked)} />
                <span class="payload">{line}</span>
              </label>)}
            </div>}
          </div>
          <div class="card">
            <h2 class="title fields-title">{t('card_review.fields')}</h2>
            {!approved && <>
              <Button onClick={() => void suggest()} disabled={busy}>{t('up.feature_f2_fields')}</Button>
              {busy && running.current && <Reading word="capture.reading" />}
              {failed && <FieldReadNotice />}
              {proposal && <SourceChip source={proposal.side ?? 'unknown'} />}
              <p class="small key-hint">{t('card_review.key_tab')} {t('card_review.key_enter')}</p>
            </>}
            {cardFields.map((field) => {
              const entry = shown[field];
              const canEdit = !approved && (!entry.quote || edits.includes(field));
              const error = refused.includes(field) && !approved ? t('reason.value_refused')
                : field === 'number' ? numberError : field === 'object_name' ? nameError : undefined;
              const hint = !approved && proposal && !entry.value.trim()
                ? t(field === 'date_received' ? 'card_review.no_date' : 'card_review.no_value') : undefined;
              const confirmed = approved || confirmations.includes(field);
              const state = confirmed ? 'card_review.approved' : edits.includes(field) ? 'card_review.edited'
                : entry.quote ? 'card_review.proposal' : null;
              const inputId = `review-${field}`;
              return <div key={field} class="stack">
                <Field id={inputId} label={t(`field.${field}`)} error={error} hint={hint}>
                  <input id={inputId} class="input" value={entry.value} readOnly={!canEdit || busy}
                    aria-invalid={error ? 'true' : undefined}
                    aria-describedby={error ? `${inputId}-err` : hint ? `${inputId}-hint` : undefined}
                    maxLength={field === 'number' ? objectSchema.properties.number.maxLength : field === 'object_name'
                      ? objectSchema.properties.name.maxLength : enums.$defs.field.properties.value.maxLength}
                    onInput={(e) => edit(field, e.currentTarget.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' && !e.isComposing) { e.preventDefault(); confirm(field); }
                    }} />
                  {state && <span class="small" role="status">{t(state)}</span>}
                  {entry.quote && <span class="small payload">{t('card_review.source_words')} {entry.quote}</span>}
                </Field>
                {!approved && <div class="row-btns">
                  {entry.quote && !canEdit && <Button disabled={busy} onClick={() => {
                    setEdits((current) => [...current, field]);
                    document.getElementById(inputId)?.focus();
                  }}><Icon name="edit" />{t('card_review.edit')}</Button>}
                  <Button kind="main" disabled={busy || confirmed || !!error && !refused.includes(field)}
                    onClick={() => confirm(field)}><Icon name="check" />{t('card_review.approve')}</Button>
                </div>}
              </div>;
            })}
            {!approved
              ? <Button kind="main" disabled={busy || !numberLength || !nameLength || !!numberError || !!nameError}
                onPointerDown={(e) => {
                  if (document.activeElement?.matches('[data-screen=S5] input[type=text], [data-screen=S5] input:not([type])')) e.preventDefault();
                }}
                onClick={() => void approve()}>{t('card_review.approve_card')}</Button>
              : object && <Button kind="main" onClick={() => go(sourceRoute(object.id))}>{t('object.view_source')}</Button>}
            {!approved && (!numberLength || !nameLength) &&
              <p class="small">{t(!numberLength ? 'reason.missing_number' : 'reason.name_missing')}</p>}
          </div>
        </div>
      </div>
    </section>
  );
}

function FieldReadNotice() {
  const { gate } = useApp();
  if (gate.kind === 'available' || gate.kind === 'unavailable' || gate.kind === 'no_api') {
    return <p role="status">{t('reason.fields_refused')}</p>;
  }
  return <ReadModelNotice gate={gate} onGet={() => {
    if (gate.kind === 'error') void app.hybrid.gate.refresh();
    else void app.hybrid.gate.get();
  }} />;
}
