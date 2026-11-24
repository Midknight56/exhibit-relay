import type { OwnerStore } from './ownerStore';

const pictureKey = (id: string) => `picture:${id}`;

export async function savePhoto(store: OwnerStore, photo: Blob) {
  const id = crypto.randomUUID();
  await store.put('blobs', pictureKey(id), photo);
  return id;
}

export const photoFor = (store: OwnerStore, id: string) => store.get<Blob>('blobs', pictureKey(id));
export const removePhoto = (store: OwnerStore, id: string) => store.del('blobs', pictureKey(id));

/** Keep a single image attachment in a format the on-device model accepts. */
export async function preparePhoto(photo: Blob): Promise<Blob> {
  if (photo.size && ['image/jpeg', 'image/png'].includes(photo.type)) return photo;
  const bitmap = await createImageBitmap(photo);
  try {
    const canvas = document.createElement('canvas');
    canvas.width = bitmap.width;
    canvas.height = bitmap.height;
    canvas.getContext('2d')!.drawImage(bitmap, 0, 0);
    return await new Promise<Blob>((resolve, reject) => {
      canvas.toBlob((blob) => blob ? resolve(blob) : reject(new Error('Invalid picture')), 'image/jpeg');
    });
  } finally {
    bitmap.close();
  }
}

export async function blobBase64(blob: Blob) {
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let binary = '';
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}
