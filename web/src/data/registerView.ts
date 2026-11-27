import { useEffect, useState } from 'preact/hooks';
import type { WorkspaceRecords } from '@shared/logic/records';
import { app, cardReviewOwner, guarded, useApp } from '../app/core';
import { photoFor } from './photos';

const empty: WorkspaceRecords = { settings: [], cards: [], objects: [], places: [], history: [] };

export function useRegisterRecords(review = false) {
  const { snap } = useApp();
  const repo = app.repo;
  const owner = review ? cardReviewOwner() : app.store;
  const [view, setView] = useState({ owner, rows: empty });
  useEffect(() => {
    let current = true;
    void guarded(() => repo.registerRecords()).then((rows) => {
      if (rows && current) setView({ owner, rows });
    });
    return () => { current = false; };
  }, [owner, repo, snap]);
  return view.owner === owner ? view.rows : empty;
}

export function usePhotoUrl(photo: Blob | string | null | undefined) {
  const store = app.store;
  const [url, setUrl] = useState<string>();
  useEffect(() => {
    setUrl(undefined);
    let live = true;
    let allocated: string | undefined;
    if (photo) {
      const read = typeof photo === 'string' ? photoFor(store, photo) : Promise.resolve(photo);
      void read.then((blob) => {
        if (blob && live) setUrl(allocated = URL.createObjectURL(blob));
      }).catch(() => undefined);
    }
    return () => {
      live = false;
      if (allocated) URL.revokeObjectURL(allocated);
    };
  }, [photo, store]);
  return url;
}
