import type { JSX } from 'preact';
import { workspaceTiles } from '@shared/logic/tiles';
import { app } from '../app/core';
import { deskRoutes, go, parse } from '../app/route';
import { useRegisterRecords } from '../data/registerView';
import { Button, t, WholeWords } from '../ui/parts';
import { Capture } from './S04Capture';
import { Review } from './S05Review';
import { ObjectScreen } from './S06Object';
import { Source } from './S07Source';
import { Duplicates } from './S08Duplicates';
import { Places } from './S09Places';
import { Unknowns } from './S10Unknowns';
import { Register, RegisterStyles } from './S11Register';
import { ImportRegister } from './S12Import';
import { History } from './S13History';
import { ScreenHead } from '../ui/frame';

const registerScreen = (screen: JSX.Element) => <><RegisterStyles />{screen}</>;

// The shell sends any route it does not own here. These routes share the Home tab.
export function Home() {
  const { name, id, q } = parse(location.hash);
  const rows = useRegisterRecords(name === deskRoutes.review);
  const owner = app.store.ownerKey;
  if (name === deskRoutes.capture) return <Capture key={app.store.ownerKey} />;
  if (name === deskRoutes.review) return <Review id={id} rows={rows} />;
  if (name === deskRoutes.source) return <Source id={id} rows={rows} />;
  if (name === deskRoutes.object) return registerScreen(<ObjectScreen key={owner} id={id} rows={rows} />);
  if (name === deskRoutes.duplicates) return registerScreen(<Duplicates key={owner} rows={rows} />);
  if (name === deskRoutes.places) return registerScreen(<Places key={owner} rows={rows} />);
  if (name === deskRoutes.unknowns) return registerScreen(<Unknowns rows={rows} />);
  if (name === deskRoutes.records) return registerScreen(<Register key={`${owner}/review`} rows={rows} reviewOnly />);
  if (name === deskRoutes.register) return registerScreen(<Register key={owner} rows={rows} />);
  if (name === deskRoutes.import) return registerScreen(<ImportRegister key={owner} />);
  if (name === deskRoutes.history) return registerScreen(<History key={`${owner}/${q.get('record') ?? ''}`} rows={rows} initial={q.get('record')} />);

  const tiles = workspaceTiles(rows);
  const actions: Record<keyof typeof tiles, string> = {
    cards_waiting: deskRoutes.review, records_in_review: deskRoutes.records,
    duplicates_to_check: deskRoutes.duplicates, unknowns: deskRoutes.unknowns,
  };
  return (
    <section data-screen="S3" class="stack">
      <ScreenHead title={t('home.title')} />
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
      <div class="row-btns">
        <Button onClick={() => go(deskRoutes.register)}>{t('register.title')}</Button>
        <Button onClick={() => go(deskRoutes.places)}>{t('locations.title')}</Button>
      </div>
      {rows.cards.length === 0 && <p>{t('home.empty')}</p>}
    </section>
  );
}
