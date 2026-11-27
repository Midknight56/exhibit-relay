import { useState } from 'preact/hooks';
import type { WorkspaceRecords } from '@shared/logic/records';
import { transcriptLines } from '../logic/desk';
import { savedText, time } from '../app/format';
import { deskRoutes, go } from '../app/route';
import { Button, Field, t, Select } from '../ui/parts';
import { ScreenHead } from '../ui/frame';

const actions: Readonly<Record<string, string>> = {
  approve: 'object.approve', approve_description: 'object.approve', link_card: 'object.link_card',
  keep: 'duplicates.keep', merge: 'duplicates.merge', renumber: 'duplicates.renumber',
  add_place: 'locations.add_place', place_add: 'locations.add_place', move: 'locations.move',
  import: 'import.run', csv_import: 'import.run', field_approve: 'card_review.approve_card',
  approve_card: 'card_review.approve_card', object_approve: 'object.approve', name: 'field.object_name', description: 'field.description',
};

export function History({ rows, initial }: { rows: WorkspaceRecords; initial?: string | null }) {
  const [record, setRecord] = useState(initial ?? '');
  const { history, objects, places, cards } = rows;
  const labels = new Map(objects.map((row) => [row.id, t('duplicates.number_pair', { left: row.number, right: row.name })]));
  const refs = new Map([...labels, ...places.map(({ id, label }) => [id, label] as const),
    ...cards.map(({ id, fields, transcript }) => [
      id, fields.number.value || transcriptLines(transcript.trim())[0]?.slice(0, 100) || t('card_review.title'),
    ] as const)]);
  const label = (id: string) => refs.get(id) || t('history.unknown_record');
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
    <ScreenHead title={t('history.title')} back={() => go(deskRoutes.register)} />
    <Field id="history-record" label={t('history.filter_by_record')}>
      <Select id="history-record" value={record} onChange={(event) => setRecord(event.currentTarget.value)}>
        <option value="">{t('history.list')}</option>
        {[...targets].map((id) => <option key={id} value={id}>{label(id)}</option>)}
      </Select>
    </Field>
    {!shown.length ? <p>{t(record ? 'history.no_matches' : 'history.empty')}</p> : <ul class="list" aria-label={t('history.list')}>
      {shown.map((row) => {
        const isReference = ['merge', 'keep', 'link_card', 'move'].includes(row.action);
        const isStatus = ['approve', 'object_approve', 'field_approve'].includes(row.action);
        const display = (value: string) => {
          if (row.action === 'keep' && !row.old) return value.split(',').map(label).join(', ');
          if (row.action === 'keep' && value === row.old && row.old !== row.new) return value;
          if (row.action === 'merge' && row.target !== row.new) return value;
          if (isReference) return label(value);
          if (isStatus && ['new', 'read'].includes(value)) return t('card_review.proposal');
          if (isStatus && ['draft', 'reviewed', 'approved'].includes(value)) return t(`object.${value}`);
          return value;
        };
        return <li key={row.id} class="card stack-s register-wrap">
          <strong>{label(row.target)}</strong>
          <dl class="table-record">
            <div><dt>{t('history.action')}</dt><dd>{t(Object.hasOwn(actions, row.action) ? actions[row.action]! : 'history.unknown_action')}</dd></div>
            <div><dt>{t('history.when')}</dt><dd><time dateTime={row.at}>{savedText(row.at)} · {time(Date.parse(row.at))}</time></dd></div>
            {row.old && <div><dt>{t('history.before')}</dt><dd>{display(row.old)}</dd></div>}
            {row.new && <div><dt>{t('history.after')}</dt><dd>{display(row.new)}</dd></div>}
          </dl>
        </li>;
      })}
    </ul>}
  </section>;
}
