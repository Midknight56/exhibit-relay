import { workspaceTiles } from '@shared/logic/tiles';
import { app } from '../app/core';
import { deskRoutes, go, parse } from '../app/route';
import { useRegisterRecords } from '../data/registerView';
import { Button, t, WholeWords } from '../ui/parts';
import { Capture } from './S04Capture';
import { Review } from './S05Review';
import { Source } from './S07Source';

// The shell sends any route it does not own here. These routes share the Home tab.
export function Home() {
  const { name, id } = parse(location.hash);
  const rows = useRegisterRecords();
  if (name === deskRoutes.capture) return <Capture key={app.store.ownerKey} />;
  if (name === deskRoutes.review) return <Review id={id} rows={rows} />;
  if (name === deskRoutes.source) return <Source id={id} rows={rows} />;
  if (name === deskRoutes.records || name === deskRoutes.duplicates || name === deskRoutes.unknowns) {
    const title = name === deskRoutes.records ? t('workspace.records_in_review')
      : name === deskRoutes.duplicates ? t('duplicates.title') : t('unknowns.title');
    return <section class="stack" data-screen="later"><h1 class="title">{title}</h1></section>;
  }

  const tiles = workspaceTiles(rows);
  const actions: Record<keyof typeof tiles, string> = {
    cards_waiting: deskRoutes.review, records_in_review: deskRoutes.records,
    duplicates_to_check: deskRoutes.duplicates, unknowns: deskRoutes.unknowns,
  };
  return (
    <section data-screen="S3" class="stack">
      <h1 class="title">{t('home.title')}</h1>
      <Button kind="main" onClick={() => go(deskRoutes.capture)}>{t('workspace.add_cards')}</Button>
      <div class="two">
        {(Object.keys(tiles) as (keyof typeof tiles)[]).map((key) => (
          <button key={key} class="rowlink" onClick={() => go(actions[key])}>
            <span class="grow"><WholeWords text={t(`workspace.${key}`)} /></span>
            <span class={key === 'duplicates_to_check' && tiles[key] ? 'chip wait mono' : 'chip plain mono'}>
              {t('workspace.tile_count', { count: tiles[key] })}
            </span>
          </button>
        ))}
      </div>
      {rows.cards.length === 0 && <p>{t('home.empty')}</p>}
    </section>
  );
}
