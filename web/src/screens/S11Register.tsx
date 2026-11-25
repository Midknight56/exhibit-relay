import { useState } from 'preact/hooks';
import type { ObjectRecord, WorkspaceRecords } from '@shared/logic/records';
import { guarded } from '../app/core';
import { exportCopy } from '../app/copy';
import { deskRoutes, go, objectRoute } from '../app/route';
import { csvForRegister, jsonForRegister } from '../logic/registerActions';
import { Button, Field, StatusPill, t } from '../ui/parts';
import { useMedia } from '../ui/theme';
import { RecordTag } from './S06Object';
import { Icon, ListCard, ScreenHead } from '../ui/frame';

const registerCss = `
.register-wrap { overflow-wrap: anywhere; }
.place-tree { padding-inline-start: var(--gap); }
.register-record-button { padding-inline: var(--gap); }
.register-print { display: none; }
.register-table { table-layout: fixed; }
.register-table :is(th, td) { overflow-wrap: anywhere; }
@media print {
  body:has(.register-print) :is(.tabbar, .topbar, .dlbar, .register-controls, .register-screen-rows, .toast, .scrim) { display: none; }
  body:has(.register-print) :is(.shell, .main, .content, .register-print) { display: block; width: auto; max-width: none; padding: initial; }
  .register-print thead { display: table-header-group; }
  .register-print tr { break-inside: avoid; }
}
`;

export function RegisterStyles() {
  return <style>{registerCss}</style>;
}

function download(text: string, format: 'csv' | 'json') {
  const url = URL.createObjectURL(new Blob([text], { type: format === 'csv' ? 'text/csv' : 'application/json' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = `exhibit-relay-register.${format}`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

type TableRow = { object: ObjectRecord; cells: string[] };

function RegisterTable({ columns, rows, print = false }: { columns: string[]; rows: TableRow[]; print?: boolean }) {
  return <table class="table register-table" aria-label={t('register.rows')}>
    <thead><tr>{columns.map((column) => <th scope="col" key={column}>{column}</th>)}</tr></thead>
    <tbody>{rows.map(({ object, cells }) => <tr key={object.id}>
      <th scope="row" class="mono">{print ? object.number : <Button small class="register-wrap register-record-button"
        onClick={() => go(objectRoute(object.id))}>
        <RecordTag number={object.number} />
      </Button>}</th>
      {cells.slice(1).map((cell, index) => <td key={columns[index + 1]}>{cell}</td>)}
    </tr>)}</tbody>
  </table>;
}

export function Register({ rows, reviewOnly = false }: { rows: WorkspaceRecords; reviewOnly?: boolean }) {
  const [filter, setFilter] = useState('');
  const [saving, setSaving] = useState(false);
  const wide = useMedia('wide');
  const places = new Map(rows.places.map(({ id, label }) => [id, label]));
  const register = (reviewOnly ? rows.objects.filter(({ status }) => status !== 'approved') : rows.objects);
  const query = filter.trim().toLocaleLowerCase();
  const columns = [
    t('field.number'), t('field.object_name'), t('field.description'), t('object.status'), t('object.location'),
  ];
  const table = register.map((object) => ({
    object,
    cells: [object.number, object.name, object.description, t(`object.${object.status}`),
      places.get(object.place_id ?? '') ?? t('object.no_location')],
  })).filter(({ cells }) => cells.some((cell) => cell.toLocaleLowerCase().includes(query)));
  const title = t(reviewOnly ? 'workspace.records_in_review' : 'register.title');
  const empty = t(register.length ? 'register.no_matches' : 'register.empty');

  async function save(format: 'csv' | 'json' | 'copy') {
    if (saving) return;
    setSaving(true);
    try {
      await guarded(async () => {
        if (format === 'copy') await exportCopy();
        else download(await (format === 'csv' ? csvForRegister() : jsonForRegister()), format);
      });
    } finally {
      setSaving(false);
    }
  }

  return <section class="stack" data-screen="S11">
    <div class="register-controls stack">
      <ScreenHead title={title} back={() => go('home')} />
      {reviewOnly
        ? <ListCard><FileRow name={t('register.title')} onClick={() => go(deskRoutes.register)} next /></ListCard>
        // The board's order: Import, Locations and History as three buttons, then Filter (they stack at large text).
        : <div class="row-btns register-tools">
          <Button onClick={() => go(deskRoutes.import)}><Icon name="upload_file" />{t('import.title')}</Button>
          <Button onClick={() => go(deskRoutes.places)}><Icon name="location_on" />{t('locations.title')}</Button>
          <Button onClick={() => go(deskRoutes.history)}><Icon name="history" />{t('history.title')}</Button>
        </div>}
      <Field id="register-filter" label={t('register.filter')}>
        <input id="register-filter" type="search" class="input" value={filter} onInput={(event) => setFilter(event.currentTarget.value)} />
      </Field>
      {!reviewOnly && <ListCard>
        <FileRow name={t('register.export_csv')} disabled={saving} onClick={() => void save('csv')} />
        <FileRow name={t('register.export_json')} disabled={saving} onClick={() => void save('json')} />
        <FileRow name={t('register.export_pdf')} onClick={() => window.print()} />
        <FileRow name={t('register.save_copy')} disabled={saving} onClick={() => void save('copy')} />
        <FileRow name={t('register.open_copy')} onClick={() => go('more?sheet=restore')} next />
      </ListCard>}
    </div>
    <div class="register-screen-rows stack">
      {table.length === 0 ? <p>{empty}</p> : wide ? <RegisterTable columns={columns} rows={table} /> :
        // A ruled ledger: the rows sit in one card, divided by a hairline. Line 1 is the tag with the status beside it.
        <ul class="ledger" aria-label={t('register.rows')}>{table.map(({ object, cells }) => <li key={object.id} class="ledger-item">
          <button class="ledger-row" onClick={() => go(objectRoute(object.id))}>
            <span class="tag-line">
              <RecordTag number={object.number} />
              <span class="tag-status"><span class="small">{columns[3]}</span>
                <StatusPill tone={object.status === 'approved' ? 'ok' : 'plain'}>{cells[3]}</StatusPill></span>
            </span>
            <span class="record-tag-name ledger-name register-wrap">{object.name}</span>
          </button>
          <dl class="table-record register-wrap">{[2, 4].map((index) =>
            <div key={columns[index]}><dt>{columns[index]}</dt><dd>{cells[index]}</dd></div>)}</dl>
        </li>)}</ul>}
    </div>
    <article class="register-print">
      <h1 class="title">{title}</h1>
      {table.length ? <RegisterTable print columns={columns} rows={table} /> : <p>{empty}</p>}
    </article>
  </section>;
}

/**
 * One file action as the kit's list row (ListCard, ListRow markup), with a real disabled state while a save runs.
 * A row that opens another screen ends in a chevron; a row that acts here has none.
 */
function FileRow({ name, onClick, disabled, next }: { name: string; onClick: () => void; disabled?: boolean; next?: boolean }) {
  return <div role="listitem" class="list-item">
    <button class="list-row" disabled={disabled} onClick={onClick}>
      <span class="row-body"><span class="row-text"><span class="row-name">{name}</span></span></span>
      {next && <Icon name="chevron_right" class="row-chevron" />}
    </button>
  </div>;
}
