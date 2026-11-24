import { useState } from 'preact/hooks';
import type { ObjectRecord, WorkspaceRecords } from '@shared/logic/records';
import { queuePairBatch } from '../ai/jobs';
import { app, guarded, useApp } from '../app/core';
import { go, objectRoute } from '../app/route';
import { duplicateReview, resolveDuplicate, returnedCandidates, type Candidate, type DuplicateAction } from '../logic/registerActions';
import { Button, Field, t } from '../ui/parts';
import { TaggedName } from './S06Object';

export function Duplicates({ rows }: { rows: WorkspaceRecords }) {
  const { jobs } = useApp();
  const [busy, setBusy] = useState(false);
  const pairJobs = jobs.filter((job) => job.kind === 'f5_pairs');
  const returned = pairJobs.filter((job) => job.status === 'done');
  const pending = pairJobs.find((job) => ['waiting', 'waiting_quota', 'running'].includes(job.status));
  const approved = rows.objects.filter((object) => object.status === 'approved');
  const { groups, candidates } = duplicateReview(rows.objects, returnedCandidates(approved, returned.map((job) => job.result)));
  const byId = new Map(rows.objects.map((row) => [row.id, row]));
  async function compare() {
    if (busy) return;
    setBusy(true);
    try {
      const job = await guarded(() => queuePairBatch(approved.map(({ id }) => id)));
      if (job?.approved) void app.hybrid.queue.tick();
    } finally {
      setBusy(false);
    }
  }
  return <section class="stack" data-screen="S8">
    <h1 class="title">{t('duplicates.title')}</h1>
    <Button small class="backbtn" onClick={() => go('home')}>{t('common.back')}</Button>
    <Button disabled={busy || approved.length < 2 || !!pending?.approved} onClick={() => void compare()}>
      {t('up.feature_f5_pairs')}
    </Button>
    {pending && <p role="status" class="flush">{t('ledger.waiting')}</p>}
    {!pending && (returned.length > 0 && !candidates.length || pairJobs.some(({ status }) => status === 'failed')) &&
      <p role="status" class="flush">{t('reason.pairs_refused')}</p>}
    {!groups.length && !candidates.length && <p>{t('duplicates.empty')}</p>}
    {groups.map(({ number, kind, object_ids }) => <Group key={number} id={object_ids[0]!} title={t(`duplicates.${kind}`)}
      records={object_ids.map((id) => byId.get(id)!)} history={rows.history} />)}
    {candidates.map((pair) => <Group key={`${pair.a}/${pair.b}`} id={`pair-${pair.a}-${pair.b}`}
      title={t('duplicates.candidate')} records={[byId.get(pair.a)!, byId.get(pair.b)!]} history={rows.history} pair={pair} />)}
  </section>;
}

function Group({ id, title, records, history, pair }: {
  id: string; title: string; records: ObjectRecord[]; history: WorkspaceRecords['history']; pair?: Candidate;
}) {
  const [first, setFirst] = useState('');
  const [second, setSecond] = useState('');
  const [renumber, setRenumber] = useState(false);
  const [target, setTarget] = useState('');
  const [number, setNumber] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const left = records.find((row) => row.id === first) ?? records[0]!;
  const remaining = records.filter((row) => row.id !== left.id);
  const right = remaining.find((row) => row.id === second) ?? remaining[0]!;
  const kept = history.some((row) => row.action === 'keep' &&
    (row.target === left.id && row.old === right.id || row.target === right.id && row.old === left.id));
  const label = (row: ObjectRecord) => t('duplicates.number_pair', { left: row.number, right: row.name });

  // Give new number changes the record picked under Record (as on Android); the other record of the pair keeps its own.
  const changed = records.find((row) => row.id === target) ?? right;
  const unchanged = changed.id === left.id ? right : left;

  async function resolve(action: DuplicateAction) {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      const result = await guarded(() => action === 'renumber'
        ? resolveDuplicate(unchanged.id, changed.id, action, number)
        : resolveDuplicate(left.id, right.id, action, number));
      if (result?.ok) {
        setRenumber(false);
        setNumber('');
      } else if (result) setError(result.reason);
    } finally {
      setBusy(false);
    }
  }

  return <article class="card stack">
    <h2 class="flush">{title}</h2>
    {/* The similar tags hang on one string that runs through their rings (er.css .strung). */}
    <ul class="strung duplicate-records">
      {records.map((record) => <li key={record.id} class="strung-item">
        <span aria-hidden="true" class="string-piece" />
        <button class="strung-row" onClick={() => go(objectRoute(record.id))}>
          <span class="register-wrap">
            <TaggedName number={record.number} name={record.name} duplicate />
          </span>
        </button>
      </li>)}
    </ul>
    {pair && <div class="stack-s">
      <p class="quote payload flush">{pair.quote_a}</p>
      <p class="quote payload flush">{pair.quote_b}</p>
    </div>}
    {records.length > 2 && <div class="two">
      <Field id={`merge-keep-${id}`} label={t('common.keep')}>
        <select id={`merge-keep-${id}`} class="input" value={left.id} disabled={busy} onChange={(event) => setFirst(event.currentTarget.value)}>
          {records.map((row) => <option value={row.id} key={row.id}>{label(row)}</option>)}
        </select>
      </Field>
      <Field id={`merge-other-${id}`} label={t('object.title')}>
        <select id={`merge-other-${id}`} class="input" value={right.id} disabled={busy} onChange={(event) => setSecond(event.currentTarget.value)}>
          {remaining.map((row) => <option value={row.id} key={row.id}>{label(row)}</option>)}
        </select>
      </Field>
    </div>}
    <div class="row-btns">
      <Button disabled={busy || kept} onClick={() => void resolve('keep')}>{t('duplicates.keep')}</Button>
      <Button disabled={busy} onClick={() => void resolve('merge')}>{t('duplicates.merge')}</Button>
      <Button disabled={busy} aria-expanded={renumber} onClick={() => setRenumber(!renumber)}>{t('duplicates.renumber')}</Button>
    </div>
    {kept && <p role="status" class="flush">{t('common.done')} · {t('duplicates.keep')}</p>}
    {renumber && <form class="stack" onSubmit={(event) => { event.preventDefault(); void resolve('renumber'); }}>
      <Field id={`renumber-record-${id}`} label={t('history.record')}>
        <select id={`renumber-record-${id}`} class="input" value={changed.id} disabled={busy}
          onChange={(event) => setTarget(event.currentTarget.value)}>
          {records.map((row) => <option value={row.id} key={row.id}>{label(row)}</option>)}
        </select>
      </Field>
      <Field id={`new-number-${id}`} label={t('duplicates.new_number')} hint={label(changed)}>
        <input id={`new-number-${id}`} class="input" required value={number} onInput={(event) => setNumber(event.currentTarget.value)} />
      </Field>
      {/* Keep the keyboard open through the tap: on a phone the tab bar comes back when the field loses focus and
          would take the tap meant for Save (the same guard as Approve card). */}
      <Button type="submit" kind="main" disabled={busy}>
        {t('common.save')}</Button>
    </form>}
    {error && <p class="err flush" role="alert">{t(error)}</p>}
  </article>;
}
