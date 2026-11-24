import type { WorkspaceRecords } from '@shared/logic/records';
import { cardRoute, go } from '../app/route';
import { cardFields, recordSources } from '../logic/desk';
import { Button, t } from '../ui/parts';
import { RecordTag } from './S06Object';
import { ScreenHead } from '../ui/frame';

export function Source({ id, rows }: { id?: string; rows: WorkspaceRecords }) {
  const object = rows.objects.find((row) => row.id === id);
  const sources = object && recordSources(object, rows.cards);
  return (
    <section data-screen="S7" class="stack">
      <ScreenHead title={t('source.title')} />
      {object && sources ? <>
        <div><RecordTag number={object.number} /></div>
        <dl class="stack list">
          {cardFields.map((field) => {
            const { line, cardId } = sources[field];
            return <div key={field} class="card">
              <dt><strong>{t(`field.${field}`)}</strong></dt>
              <dd class="quote payload flush">{line ?? t('source.typed_by_hand')}</dd>
              {cardId && <dd class="flush"><Button onClick={() => go(cardRoute(cardId))}>{t('source.open_card')}</Button></dd>}
            </div>;
          })}
        </dl>
      </> : <p>{t('source.empty')}</p>}
    </section>
  );
}
