import type { WorkspaceRecords } from '@shared/logic/records';
import { cardRoute, go } from '../app/route';
import { cardFields, recordSources } from '../logic/desk';
import { Button, t } from '../ui/parts';

export function Source({ id, rows }: { id?: string; rows: WorkspaceRecords }) {
  const object = rows.objects.find((row) => row.id === id);
  const sources = object && recordSources(object, rows.cards);
  return (
    <section data-screen="S7" class="stack">
      <h1 class="title">{t('source.title')}</h1>
      {object && sources ? <>
        <p class="chip plain mono">{t('object.number_tag', { number: object.number })}</p>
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
