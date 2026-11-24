import { checkObjectProof } from '@shared/logic/unknowns';
import type { WorkspaceRecords } from '@shared/logic/records';
import { go, objectRoute } from '../app/route';
import { Button, t } from '../ui/parts';
import { RecordTag } from './S06Object';

export function Unknowns({ rows }: { rows: WorkspaceRecords }) {
  const proof = checkObjectProof(rows.cards, rows.places);
  const missing = rows.objects.map((object) => ({ object, kinds: proof(object) })).filter(({ kinds }) => kinds.length);
  return <section class="stack" data-screen="S10">
    <h1 class="title">{t('unknowns.title')}</h1>
    <Button small class="backbtn" onClick={() => go('home')}>{t('common.back')}</Button>
    {missing.length ? <ul class="list stack-s" aria-label={t('unknowns.list')}>
      {missing.map(({ object, kinds }) => <li key={object.id} class="card stack-s register-wrap">
        <div><RecordTag number={object.number} /> <strong>{object.name}</strong></div>
        <ul>{kinds.map((kind) => <li key={kind}>{t(`unknown.kind.${kind}`)}</li>)}</ul>
        <Button onClick={() => go(objectRoute(object.id))}>{t('unknowns.open_record')}</Button>
      </li>)}
    </ul> : <p>{t('unknowns.empty')}</p>}
  </section>;
}
