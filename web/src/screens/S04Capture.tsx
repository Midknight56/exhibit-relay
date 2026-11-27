import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import cardSchema from '@shared/schemas/card.schema.json';
import { readCardPicture } from '../ai/features';
import { app, guarded, useApp, type AppGateState } from '../app/core';
import { cardRoute, go } from '../app/route';
import { preparePhoto, removePhoto, savePhoto } from '../data/photos';
import { usePhotoUrl } from '../data/registerView';
import { cardPhotoAfter, cardPhotoDigitWords } from '../logic/cardPhotoCheck';
import { Button, Field, Reading, SourceChip, t, type ChipSource } from '../ui/parts';
import { ReadModelNotice } from '../ui/modelCard';
import { ScreenHead } from '../ui/frame';

type CaptureItem = { photo: Blob | null; text: string; source: ChipSource; refused: boolean };

export function Capture() {
  const { gate } = useApp();
  const picker = useRef<HTMLInputElement>(null);
  const camera = useRef<HTMLInputElement>(null);
  const reading = useRef<AbortController | undefined>(undefined);
  const saving = useRef(false);
  const firstSaved = useRef<string | undefined>(undefined);
  const [pictureGate, setPictureGate] = useState<AppGateState>(gate);
  const available = pictureGate.kind === 'available';
  const showModelNotice = pictureGate.kind === 'checking' || pictureGate.kind === 'downloadable' || pictureGate.kind === 'downloading' || pictureGate.kind === 'error';
  const [readingNow, setReadingNow] = useState(false);
  const [savingNow, setSavingNow] = useState(false);
  const [pending, setPending] = useState<CaptureItem[]>([]);
  const [typing, setTyping] = useState(false);
  const [text, setText] = useState('');
  const [photoText, setPhotoText] = useState<string | null>(null);
  const photoDigits = useMemo(() => cardPhotoDigitWords(photoText), [photoText]);
  const current = pending[0];
  const url = usePhotoUrl(current?.photo);

  useEffect(() => {
    if (gate.kind === 'checking') return;
    const ctl = new AbortController();
    const inputs = app.hybrid.router.feature('f1_card_text').expectedInputs!;
    if (gate.kind === 'downloading' || gate.kind === 'error') setPictureGate(gate);
    else void app.hybrid.gate.check(inputs, ctl.signal).then(setPictureGate).catch(() => undefined);
    return () => ctl.abort();
  }, [gate]);
  useEffect(() => () => reading.current?.abort(), []);

  async function add(files: File[]) {
    if (files.length === 0 || reading.current || saving.current || current) return;
    const ctl = new AbortController();
    const owner = app.store;
    reading.current = ctl;
    setReadingNow(true);
    const batch: CaptureItem[] = [];
    try {
      for (const file of files) {
        let photo: Blob | null = null;
        try { photo = await preparePhoto(file); } catch { /* The person can type this card. */ }
        const proposal = photo && !showModelNotice ? await readCardPicture(photo, ctl.signal) : null;
        if (ctl.signal.aborted || owner !== app.store) return;
        if (!showModelNotice) app.telemetry.log('card_read', { side: 'device', outcome: proposal ? 'read' : 'refused' });
        batch.push({
          photo, text: proposal?.text ?? '',
          source: proposal?.side === 'device' || proposal?.side === 'cloud' ? proposal.side : 'unknown',
          refused: !showModelNotice && !proposal,
        });
      }
      setTyping(showModelNotice);
      setText(batch[0]!.text);
      setPhotoText(cardPhotoAfter(null, 'photo', batch[0]!.text));
      setPending(batch);
    } finally {
      reading.current = undefined;
      if (!ctl.signal.aborted) setReadingNow(false);
    }
  }

  async function save() {
    if (!text.trim() || reading.current || saving.current) return;
    saving.current = true;
    setSavingNow(true);
    const owner = app.store;
    const repo = app.repo;
    const side = current?.text && !typing ? 'device' : 'typed';
    try {
      const card = await guarded(async () => {
        const photoId = current?.photo ? await savePhoto(owner, current.photo) : null;
        try {
          return await repo.saveCard({ transcript: text, side, photo_local_id: photoId });
        } catch (error) {
          if (photoId) await removePhoto(owner, photoId);
          throw error;
        }
      });
      if (!card || owner !== app.store) return;
      app.telemetry.log('card_add', { source: current ? 'picture' : 'typed', count_bucket: 'single' });
      firstSaved.current ??= card.id;
      if (pending.length > 1) {
        const next = pending[1]!;
        setTyping(!next.refused && !next.text);
        setText(next.text);
        setPhotoText(cardPhotoAfter(null, 'photo', next.text));
        setPending((items) => items.slice(1));
      } else {
        setPhotoText(cardPhotoAfter(photoText, 'save'));
        go(cardRoute(firstSaved.current));
      }
    } finally {
      saving.current = false;
      setSavingNow(false);
    }
  }

  return (
    <section data-screen="S4" class="stack">
      <ScreenHead title={t('capture.title')} />
      {showModelNotice ? <ReadModelNotice gate={pictureGate} onGet={() => {
        if (pictureGate.kind === 'error' && pictureGate.reason === 'check_failed' && gate.kind !== 'error') {
          const inputs = app.hybrid.router.feature('f1_card_text').expectedInputs!;
          void app.hybrid.gate.check(inputs).then(setPictureGate);
        } else if (pictureGate.kind === 'error') void app.hybrid.gate.refresh();
        else void app.hybrid.gate.get();
      }} /> : <p>{t(available ? 'capture.empty' : 'capture.model_missing')}</p>}
      {!current && <div class="card stack" onDragOver={(e) => e.preventDefault()} onDrop={(e) => {
        e.preventDefault();
        void add(Array.from(e.dataTransfer?.files ?? []));
      }}>
        <div class="row-btns">
          <Button disabled={readingNow || savingNow} onClick={() => picker.current?.click()}>{t('capture.drop_files')}</Button>
          <Button disabled={readingNow || savingNow} onClick={() => camera.current?.click()}>{t('capture.camera')}</Button>
        </div>
        <input type="file" ref={picker} accept="image/*" multiple onChange={(e) => {
          void add(Array.from(e.currentTarget.files ?? []));
          e.currentTarget.value = '';
        }} />
        <input type="file" ref={camera} accept="image/*" capture="environment" onChange={(e) => {
          void add(Array.from(e.currentTarget.files ?? []));
          e.currentTarget.value = '';
        }} />
      </div>}
      {readingNow && <Reading word="capture.reading" />}
      {current && <>
        {url && <div><img class="crop-preview" src={url} alt={t('card_review.picture')} /></div>}
        {current.refused
          ? <p role="status">{t('reason.picture_refused')}</p>
          : current.text && <div class="stack"><p role="status">{t('capture.read')}</p><SourceChip source={current.source} /></div>}
      </>}
      {!typing && !current?.text && !readingNow && <Button kind="main" onClick={() => setTyping(true)}>{t('capture.type')}</Button>}
      {(typing || current?.text) && !readingNow && (
        <form class="stack" onSubmit={(e) => { e.preventDefault(); void save(); }}>
          <Field id="capture-text" label={t('capture.card_text')}>
            <textarea id="capture-text" class="input" value={text} maxLength={cardSchema.properties.transcript.maxLength}
              aria-describedby={photoDigits === null ? undefined : 'capture-photo-check'}
              onInput={(e) => {
                const value = e.currentTarget.value;
                setText(value);
                const change = (e as InputEvent).inputType === 'insertFromPaste' ? 'paste' : 'edit';
                setPhotoText((previous) => cardPhotoAfter(previous, change, value));
              }} required />
            {photoDigits !== null && <div id="capture-photo-check" class="small" role="status">
              <strong>{t('capture.photo_check')}</strong>
              <div>{t('capture.photo_check_detail')}</div>
              {photoDigits.length > 0 && <div class="long-word">
                {t('capture.photo_check_digits', { words: photoDigits.join(', ') })}
              </div>}
            </div>}
          </Field>
          <Button kind="main" type="submit" disabled={!text.trim() || savingNow} onPointerDown={(e) => {
            // Keep the phone tab bar from reappearing over the button before the tap ends.
            if (document.activeElement?.id === 'capture-text') e.preventDefault();
          }}>
            {t(current?.text && !typing ? 'capture.confirm_text' : 'capture.save')}
          </Button>
        </form>
      )}
    </section>
  );
}
