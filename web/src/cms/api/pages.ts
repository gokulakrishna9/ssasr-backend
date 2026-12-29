import { apiGet } from './client';

/** What the public API returns for a page (backend design, "Public output"). Hidden tabs and sections never arrive. */
export interface RichNode {
  type: string;
  text?: string;
  attrs?: Record<string, unknown>;
  marks?: { type: string; attrs?: Record<string, unknown> }[];
  content?: RichNode[];
}

export interface CmsSection {
  id: number;
  placement: 'TOP' | 'BOTTOM';
  heading?: string;
  body: RichNode;
}

export interface CmsTab {
  slug: string;
  title: string;
  hasCodeContent: boolean;
  sections: CmsSection[];
}

export interface CmsPage {
  id: number;
  path: string;
  kind: 'CONTENT' | 'GROUP';
  title: string;
  metaDescription?: string;
  /** For a GROUP: the path of its first published child. */
  redirectTo?: string;
  tabs: CmsTab[];
}

export interface CmsNavNode {
  path: string;
  label: string;
  kind: 'CONTENT' | 'GROUP' | 'LINK';
  linkTarget?: string;
  children: CmsNavNode[];
}

// Pages and the menu are kept in memory for the session (design "Loading"). A failed request is not kept.
const pages = new Map<string, Promise<CmsPage>>();
const loadedPages = new Map<string, CmsPage>();
let navigation: Promise<CmsNavNode[]> | null = null;
let loadedNavigation: CmsNavNode[] | null = null;

/** The page when it was fetched before in this session, so that going back to it shows it at once. */
export function peekPage(path: string): CmsPage | undefined {
  return loadedPages.get(path);
}

export function peekNavigation(): CmsNavNode[] | null {
  return loadedNavigation;
}

export function getPage(path: string): Promise<CmsPage> {
  let pending = pages.get(path);
  if (!pending) {
    pending = apiGet<CmsPage>(`/pages?path=${encodeURIComponent(path)}`);
    pages.set(path, pending);
    pending.then((page) => loadedPages.set(path, page)).catch(() => {
      if (pages.get(path) === pending) pages.delete(path);
    });
  }
  return pending;
}

export function getNavigation(): Promise<CmsNavNode[]> {
  if (!navigation) {
    const pending = apiGet<CmsNavNode[]>('/navigation');
    navigation = pending;
    pending.then((tree) => {
      loadedNavigation = tree;
    }).catch(() => {
      if (navigation === pending) navigation = null;
    });
  }
  return navigation;
}

/** For tests: forget everything that was fetched. */
export function clearCmsCache(): void {
  pages.clear();
  loadedPages.clear();
  navigation = null;
  loadedNavigation = null;
}