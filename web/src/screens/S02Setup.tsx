import { useState } from 'preact/hooks';
import { app } from '../app/core';
import { act } from '../app/act';
import { go } from '../app/route';
import { WorkspaceExistsError } from '../data/repo';
import { Field, t } from '../ui/parts';
import { nameHint } from '../app/strings';
import settingsSchema from '@shared/schemas/settings.schema.json';
import { ScreenHead } from '../ui/frame';

export function Setup() {
  const [name, setName] = useState('');
  const [pattern, setPattern] = useState(t('register_setup.pattern_example'));
  const [busy, setBusy] = useState(false);

  async function start() {
    if (busy || !name.trim() || !pattern.trim()) return;
    setBusy(true);
    try {
      const saved = await act('workspace_create', {}, async () => {
        try {
          await app.repo.createWorkspace({ name }, { pattern });
          return true;
        } catch (error) {
          if (!(error instanceof WorkspaceExistsError)) throw error;
          await app.repo.load();
          return false;
        }
      }, (created) => created ? 'success' : 'blocked');
      if (saved !== undefined) {
        if (saved) {
          app.telemetry.log('workspace_create');
          app.telemetry.log('setup_save');
        }
        go('home', true);
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <section data-screen="S2" class="stack">
      <ScreenHead title={t('register_setup.title')} />
      <form class="stack" onSubmit={(e) => { e.preventDefault(); void start(); }}>
        <Field id="workspace-name" label={t('register_setup.workspace_name')}>
          <input id="workspace-name" class="input" value={name} placeholder={nameHint()} maxLength={60} required onInput={(e) => setName(e.currentTarget.value)} />
        </Field>
        <Field id="numbering-pattern" label={t('register_setup.numbering_pattern')} hint={t('register_setup.first_run')}>
          <input id="numbering-pattern" class="input" value={pattern} required list="numbering-examples"
            maxLength={settingsSchema.properties.pattern.maxLength} onInput={(e) => setPattern(e.currentTarget.value)} />
          <datalist id="numbering-examples"><option value={t('register_setup.pattern_example')} /></datalist>
        </Field>
        <button type="submit" class="btn main" disabled={busy || !name.trim() || !pattern.trim()}
          aria-describedby={name.trim() ? undefined : 'start-reason'}>{t('register_setup.start')}</button>
        {!name.trim() && <p id="start-reason" class="small">{t('setup.name_required')}</p>}
      </form>
    </section>
  );
}
