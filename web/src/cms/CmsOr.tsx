import type { ReactNode } from 'react';
import { useCmsPage } from './CmsContext';
import CmsSections from './CmsSections';

/**
 * "CMS text or built-in text". With a CMS answer it shows the Sections of the placement (and nothing when an Editor
 * removed them all); with none (no backend, a timeout, an error, or the CMS switched off) it shows the built-in text.
 */
export default function CmsOr({ placement, fallback }: { placement: 'TOP' | 'BOTTOM'; fallback: ReactNode }) {
  const page = useCmsPage();
  if (!page) return <>{fallback}</>;
  return <CmsSections placement={placement} />;
}