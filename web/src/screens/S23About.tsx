import appInfo from '@shared/tables/app.json';
import { t, Button } from '../ui/parts';
import { go } from '../app/route';
import { useApp } from '../app/core';
import { ScreenHead } from '../ui/frame';

export function About() {
  const s = useApp();
  return (
    <section data-screen="S23" class="stack">
      <ScreenHead title={t('about.title')} back={() => go(s.snap.workspace ? 'more' : 'tour')} />
      <h2 class="title">{t('about.not_title')}</h2>
      <p>{t('about.not')}</p>
      <h2 class="title">{t('about.data_title')}</h2>
      <p>{t('about.data')}</p>
      <h2 class="title">{t('about.appcheck_title')}</h2>
      <p>{t('app.about.cloud')}</p>
      <p>{t('about.licence')} {appInfo.maker}</p>
      <p class="small mono">{t('about.version', { v: appInfo.version })}</p>
    </section>
  );
}
