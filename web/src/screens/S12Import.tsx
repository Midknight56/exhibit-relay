import { useRef, useState } from 'preact/hooks';
import type { CsvColumns } from '@shared/logic/csv';
import { guarded } from '../app/core';
import { deskRoutes, go } from '../app/route';
import { importRegisterCsv, previewRegisterCsv } from '../logic/registerActions';
import { Button, Field, t, Select } from '../ui/parts';
import { ScreenHead } from '../ui/frame';

const fields = ['number', 'name', 'description', 'place'] as const;
type Column = typeof fields[number];
type Preview = Awaited<ReturnType<typeof previewRegisterCsv>>;
type Mapping = Record<Column, number>;
const defaults: Mapping = { number: 0, name: 1, description: -1, place: -1 };

// Read labels for the picker. The shared import parser owns all validation and line numbers.
function columnLabels(csv: string): string[] {
  const header = csv.replace(/^\uFEFF/, '').match(/^(?:"(?:[^"]|"")*"|[^",\r\n]*)(?:,(?:"(?:[^"]|"")*"|[^",\r\n]*))*/u)?.[0] ?? '';
  return [...header.matchAll(/(?:^|,)(?:"((?:[^"]|"")*)"|([^",]*))/gu)]
    .map(([, quoted, raw]) => quoted?.replaceAll('""', '"') ?? raw ?? '');
}

export function ImportRegister() {
  const picker = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<{ text: string; headers: string[] }>();
  const [columns, setColumns] = useState<Mapping>(defaults);
  const [preview, setPreview] = useState<Preview>();
  const [summary, setSummary] = useState<{ joined: number; imported: number }>();
  const [busy, setBusy] = useState(false);

  async function pick(picked?: File) {
    setFile(undefined);
    setPreview(undefined);
    setSummary(undefined);
    if (!picked) return;
    setBusy(true);
    try {
      const text = await guarded(() => picked.text());
      if (text === undefined) return;
      const headers = columnLabels(text);
      const mapping = { ...defaults };
      for (const field of fields) {
        const index = headers.findIndex((value) => [field, t(`csv.column.${field}`).toLowerCase()].includes(value.trim().toLowerCase()));
        if (index !== -1) mapping[field] = index;
        else if (mapping[field] >= headers.length) mapping[field] = -1;
      }
      setColumns(mapping);
      setFile({ text, headers });
    } finally {
      setBusy(false);
    }
  }

  async function read(run: boolean) {
    if (!file || busy) return;
    setBusy(true);
    const mapping: CsvColumns = {
      number: columns.number, name: columns.name,
      description: columns.description === -1 ? undefined : columns.description,
      place: columns.place === -1 ? undefined : columns.place,
    };
    try {
      if (run) {
        const result = await guarded(() => importRegisterCsv(file.text, mapping));
        if (result) {
          setPreview(result);
          setSummary({ joined: result.joined, imported: result.good.length });
        }
      } else {
        setPreview(await guarded(() => previewRegisterCsv(file.text, mapping)));
      }
    } finally {
      setBusy(false);
    }
  }

  return <section class="stack" data-screen="S12">
    <ScreenHead title={t('import.title')} back={() => go(deskRoutes.register)} />
    {/* The file box itself is not drawn: this button opens it, for a finger and a keyboard alike. */}
    <Button onClick={() => picker.current?.click()} disabled={busy}>{t('import.choose_csv')}</Button>
    <input id="import-csv" ref={picker} type="file" aria-label={t('import.choose_csv')} accept=".csv,text/csv" disabled={busy}
      onChange={(event) => {
        const picked = event.currentTarget.files?.[0];
        event.currentTarget.value = '';
        void pick(picked);
      }} />
    {!file && !busy && <p>{t('import.empty')}</p>}
    {file && <section class="card stack">
      <h2 class="flush">{t('import.column_map')}</h2>
      <div class="two">{fields.map((field) => <Field id={`csv-${field}`} key={field} label={t(`csv.column.${field}`)}>
        <Select id={`csv-${field}`} value={columns[field]} disabled={busy || !!summary}
          onChange={(event) => {
            setColumns({ ...columns, [field]: Number(event.currentTarget.value) });
            setPreview(undefined);
          }}>
          <option value={-1}>{t('import.no_column')}</option>
          {file.headers.map((name, index) => <option value={index} key={index}>{name || index + 1}</option>)}
        </Select>
      </Field>)}</div>
      {!summary && <Button disabled={busy} onClick={() => void read(false)}>{t('import.preview')}</Button>}
    </section>}
    {preview && <section class="card stack">
      {summary ? <div class="stack-s" role="status">
        <strong>{t('common.done')} · {t('workspace.records', { n: summary.imported })}</strong>
        <span>{t('duplicates.groups')} · {t('workspace.records', { n: summary.joined })}</span>
      </div> : <>
        <h2 class="flush">{t('import.ready_count', { count: preview.good.length })}</h2>
        {preview.good.length > 0 && <ul class="list stack-s register-wrap">
          {preview.good.map((row, index) => <li key={index}><span class="mono">{row.number}</span> {row.name}</li>)}
        </ul>}
      </>}
      {preview.bad.length > 0 && <>
        <h2 class="flush">{t('import.bad_count', { count: preview.bad.length })}</h2>
        <ul class="list stack-s" aria-label={t('import.reason')}>
          {preview.bad.map(({ line, reason }) => <li class="stack-s" key={line}>
            <strong>{t('import.row', { row: line })}</strong>
            <span>{t(`reason.${reason}`)}</span>
          </li>)}
        </ul>
      </>}
      {!summary && <Button kind="main" disabled={busy || !preview.good.length} onClick={() => void read(true)}>{t('import.run')}</Button>}
    </section>}
  </section>;
}
