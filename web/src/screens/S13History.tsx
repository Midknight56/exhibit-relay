import { useState } from 'preact/hooks';
import type { WorkspaceRecords } from '@shared/logic/records';
import { savedText, time } from '../app/format';
import { deskRoutes, go } from '../app/route';
import { Button, Field, t } from '../ui/parts';

const actions: Readonly<Record<string, string>> = {
  approve: 'object.approve', approve_description: 'object.approve', link_card: 'object.link_card',
  keep: 'duplicates.keep', merge: 'duplicates.merge', renumber: 'duplicates.renumber',
  add_place: 'locations.add_place', move: 'locations.move', import: 'import.run',
};

export function History({ rows, initial }: { rows: WorkspaceRecords; initial?: string | null }) {
  const [record, setRecord] = useState(initial ?? '');
  const { history, objects, places, cards } = rows;
  const labels = new Map(objects.map((row) => [row.id, t('duplicates.number_pair', { left: row.number, right: row.name })]));
  const refs = new Map([...labels, ...places.map(({ id, label }) => [id, label] as const),
    ...cards.map(({ id, fields }) => [id, fields.object_name.value || fields.number.value] as const)]);
  const targets = new Set(history.map(({ target }) => target));
  for (const { action, old } of history) if (action === 'merge' && old) targets.add(old);
  const lineage = new Set([record]);
  for (let previousCount = 0; previousCount !== lineage.size;) {
    previousCount = lineage.size;
    for (const row of history) if (row.action === 'merge' && lineage.has(row.target)) lineage.add(row.old);
  }
  const shown = history.filter(({ target }) => !record || lineage.has(target))
    .sort((left, right) => right.at.localeCompare(left.at) || left.id.localeCompare(right.id));

  return <section class="stack" data-screen="S13">
    <h1 class="title">{t('history.title')}</h1>
    <Button small class="backbtn" onClick={() => go(deskRoutes.register)}>{t('common.back')}</Button>
    <Field id="history-record" label={t('history.filter_by_record')}>
      <select id="history-record" class="input" value={record} onChange={(event) => setRecord(event.currentTarget.value)}>
        <option value="">{t('history.list')}</option>
        {[...targets].map((id) => <option key={id} value={id}>{refs.get(id) || id}</option>)}
      </select>
    </Field>
    {!shown.length ? <p>{t(record ? 'history.no_matches' : 'history.empty')}</p> : <ul class="list" aria-label={t('history.list')}>
      {shown.map((row) => {
        const isReference = ['merge', 'keep', 'link_card', 'move'].includes(row.action);
        const display = (value: string) => isReference ? refs.get(value) || value : value;
        return <li key={row.id} class="card stack-s register-wrap">
          <strong>{refs.get(row.target) || row.target}</strong>
          <dl class="table-record">
            <div><dt>{t('history.action')}</dt><dd>{actions[row.action] ? t(actions[row.action]!) : row.action}</dd></div>
            <div><dt>{t('history.when')}</dt><dd><time dateTime={row.at}>{savedText(row.at)} · {time(Date.parse(row.at))}</time></dd></div>
            {row.old && <div><dt>{t('history.before')}</dt><dd>{display(row.old)}</dd></div>}
            {row.new && <div><dt>{t('history.after')}</dt><dd>{display(row.new)}</dd></div>}
          </dl>
        </li>;
      })}
    </ul>}
  </section>;
}
