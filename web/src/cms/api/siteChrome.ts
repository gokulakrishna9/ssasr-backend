import { apiGet } from './client';
import type { PublicMediaRef } from '../components/carousel/presets';

/**
 * The published header and footer (`GET /api/v1/site-chrome`, layout spec Requirement 15.8). Hidden parts and images
 * visitors may not see are already left out by the backend. Before the first publish both parts are empty.
 */
export type ChromeHeight = 'SMALL' | 'MEDIUM' | 'LARGE';
export type ChromeTextStyle = 'TITLE' | 'SUBTITLE' | 'SMALL';

export interface ChromeTextItem {
  kind: 'TEXT';
  id: string;
  text: string;
  style: ChromeTextStyle;
  link?: string;
}

export interface ChromeImageItem {
  kind: 'IMAGE';
  id: string;
  image: PublicMediaRef;
  height: ChromeHeight;
  link?: string;
}

export type ChromeItem = ChromeTextItem | ChromeImageItem;

export interface ChromePart {
  logo?: { image: PublicMediaRef; height: ChromeHeight };
  title?: { text: string };
  extras: ChromeItem[];
}

export interface SiteChrome {
  header: ChromePart;
  footer: ChromePart;
}

let pending: Promise<SiteChrome> | null = null;
let loaded: SiteChrome | null = null;

/** The answer of this visit, once it came. */
export function peekSiteChrome(): SiteChrome | null {
  return loaded;
}

/** Asked once per visit; a failed request is not kept, so the next page view asks again. */
export function getSiteChrome(): Promise<SiteChrome> {
  if (!pending) {
    const request = apiGet<SiteChrome>('/site-chrome');
    pending = request;
    request.then(
      (chrome) => {
        loaded = chrome;
      },
      () => {
        if (pending === request) pending = null;
      },
    );
  }
  return pending;
}

/** For tests. */
export function clearSiteChromeCache(): void {
  pending = null;
  loaded = null;
}
