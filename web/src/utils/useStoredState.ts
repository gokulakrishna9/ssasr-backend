import { useCallback, useEffect, useState } from 'react';

function read(key: string, initial: boolean): boolean {
  try {
    const raw = window.localStorage.getItem(key);
    return raw === null ? initial : raw === 'true';
  } catch {
    // Private browsing or storage switched off: use the default.
    return initial;
  }
}

/**
 * A yes/no choice kept in the browser's local storage (layout spec, Requirement 16.3): no cookie, nothing sent to the
 * backend. Storage errors are ignored, so the choice then lasts for the page only. Other tabs of the site follow a
 * change through the `storage` event.
 */
export default function useStoredState(key: string, initial: boolean): [boolean, (value: boolean) => void] {
  const [value, setValue] = useState(() => read(key, initial));

  useEffect(() => {
    const onStorage = (e: StorageEvent) => {
      if (e.key === key) setValue(e.newValue === null ? initial : e.newValue === 'true');
    };
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, [key, initial]);

  const set = useCallback(
    (next: boolean) => {
      setValue(next);
      try {
        window.localStorage.setItem(key, String(next));
      } catch {
        /* storage not available: the choice lasts for this page only */
      }
    },
    [key],
  );
  return [value, set];
}
