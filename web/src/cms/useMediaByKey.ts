import { useEffect, useState } from 'react';
import { apiGet, cmsEnabled } from './api/client';

/** A cleared file found by its key (`GET /api/v1/media/key/{key}`, layout spec Requirement 12.8). */
export interface KeyedMedia {
  id: number;
  kind: 'IMAGE' | 'VIDEO' | 'DOCUMENT';
  src: string;
  title?: string;
  poster?: string;
}

export type KeyedMediaState = { status: 'loading' } | { status: 'ready'; media: KeyedMedia } | { status: 'missing' };

// One request per key per visit; a failed lookup is not kept, so the next page view asks again.
const lookups = new Map<string, Promise<KeyedMedia>>();
const found = new Map<string, KeyedMedia>();

function lookup(key: string): Promise<KeyedMedia> {
  let pending = lookups.get(key);
  if (!pending) {
    pending = apiGet<KeyedMedia>(`/media/key/${encodeURIComponent(key)}`);
    lookups.set(key, pending);
    pending.then(
      (m) => found.set(key, m),
      () => lookups.delete(key),
    );
  }
  return pending;
}

/** For tests. */
export function clearMediaKeyCache(): void {
  lookups.clear();
  found.clear();
}

function initial(key: string): KeyedMediaState {
  if (!cmsEnabled()) return { status: 'missing' };
  const known = found.get(key);
  return known ? { status: 'ready', media: known } : { status: 'loading' };
}

/**
 * The file a built-in page shows by its key, for example the lab tour video on Home and Gallery (Requirement 12.9).
 * While the answer comes the state is `loading`; a 404, a timeout or no backend is `missing`, and the page shows the
 * "Video missing" notice.
 */
export default function useMediaByKey(key: string): KeyedMediaState {
  const [state, setState] = useState<KeyedMediaState>(() => initial(key));
  useEffect(() => {
    const start = initial(key);
    setState(start);
    if (start.status !== 'loading') return undefined;
    let cancelled = false;
    lookup(key).then(
      (media) => !cancelled && setState({ status: 'ready', media }),
      () => !cancelled && setState({ status: 'missing' }),
    );
    return () => {
      cancelled = true;
    };
  }, [key]);
  return state;
}
