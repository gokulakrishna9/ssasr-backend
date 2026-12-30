import { useEffect } from 'react';
import { useLocation } from 'react-router-dom';

export interface DocumentMetaValue {
  title: string;
  description: string;
}

export interface DocumentMetaProps {
  /** Metadata for a router path (pathname without the base path) and the selected Tab (`?tab=`, Requirement 17.8). */
  resolve: (path: string, tab: string | null) => DocumentMetaValue;
}

/** Creates or updates one <meta> tag in the document head. */
function setMeta(attr: 'name' | 'property', key: string, content: string) {
  let tag = document.head.querySelector<HTMLMetaElement>(`meta[${attr}="${key}"]`);
  if (!tag) {
    tag = document.createElement('meta');
    tag.setAttribute(attr, key);
    document.head.appendChild(tag);
  }
  tag.setAttribute('content', content);
}

/**
 * Sets the page title, description and Open Graph tags on every route and Tab change
 * (content-gaps Req 11.1 to 11.3). Renders nothing. No dependency is needed for this.
 */
export default function DocumentMeta({ resolve }: DocumentMetaProps) {
  const { pathname, search } = useLocation();
  const tab = new URLSearchParams(search).get('tab');
  useEffect(() => {
    const meta = resolve(pathname, tab);
    document.title = meta.title;
    setMeta('name', 'description', meta.description);
    setMeta('property', 'og:title', meta.title);
    setMeta('property', 'og:description', meta.description);
    setMeta('property', 'og:url', window.location.href);
    setMeta('property', 'og:type', 'website');
  }, [pathname, tab, resolve]);
  return null;
}
