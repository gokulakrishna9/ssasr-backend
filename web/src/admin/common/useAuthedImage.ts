import { useEffect, useState } from 'react';
import { fetchImage } from '../api/http';

// Blob URLs by admin file address, for the session. The images are small in number (the library has tens).
const cache = new Map<string, Promise<string>>();

/** The blob URL of an image of the media library, loaded with the access token. Null while loading or on error. */
export default function useAuthedImage(adminUrl: string | null | undefined): string | null {
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (!adminUrl) return;
    let cancelled = false;
    let pending = cache.get(adminUrl);
    if (!pending) {
      pending = fetchImage(adminUrl);
      cache.set(adminUrl, pending);
      pending.catch(() => cache.delete(adminUrl));
    }
    pending.then(
      (u) => !cancelled && setUrl(u),
      () => !cancelled && setUrl(null),
    );
    return () => {
      cancelled = true;
    };
  }, [adminUrl]);
  return adminUrl ? url : null;
}

/** For tests. */
export function clearImageCache(): void {
  cache.clear();
}