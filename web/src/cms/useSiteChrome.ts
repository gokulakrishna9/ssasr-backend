import { useEffect, useState } from 'react';
import { cmsEnabled } from './api/client';
import { getSiteChrome, peekSiteChrome } from './api/siteChrome';
import type { SiteChrome } from './api/siteChrome';

/**
 * The published header and footer, or null: before the answer comes, without a backend, on a timeout or an error.
 * With null, and for every part the answer leaves out, the header and footer show what they show today
 * (layout spec, Requirement 15.9).
 */
export default function useSiteChrome(): SiteChrome | null {
  const [chrome, setChrome] = useState<SiteChrome | null>(() => (cmsEnabled() ? peekSiteChrome() : null));
  useEffect(() => {
    if (!cmsEnabled()) return undefined;
    let cancelled = false;
    getSiteChrome().then(
      (answer) => !cancelled && setChrome(answer),
      () => {
        /* keep today's header and footer */
      },
    );
    return () => {
      cancelled = true;
    };
  }, []);
  return chrome;
}
