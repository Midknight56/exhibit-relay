import { useEffect, useState } from 'preact/hooks';
import { app } from '../app/core';
import { photoFor } from './photos';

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
