import { createContext, useContext, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import type { CmsPage, CmsSection, CmsTab } from './api/pages';
import type { DocumentMetaValue } from '../components/DocumentMeta';

/** The page that CmsPageRoute fetched. It is null when there is no CMS answer (the built-in content shows). */
const CmsPageContext = createContext<CmsPage | null>(null);
export const CmsPageProvider = CmsPageContext.Provider;
export function useCmsPage(): CmsPage | null {
  return useContext(CmsPageContext);
}

/**
 * The Section that a page shows as its subtitle (PageShell, BioPhoton pages): the first Section of the first Tab, when
 * it has no heading and is one paragraph. The seed generator writes the built-in subtitle as exactly that.
 */
export function subtitleSection(page: CmsPage | null): CmsSection | null {
  const first = page?.tabs[0]?.sections[0];
  // A component section is never the subtitle (layout spec, Requirement 11).
  if (!first || first.heading || first.placement !== 'TOP' || first.kind === 'COMPONENT' || !first.body) return null;
  const blocks = first.body.content ?? [];
  return blocks.length === 1 && blocks[0].type === 'paragraph' ? first : null;
}

/** The id of the Section shown as the subtitle, so it is not shown a second time in the list. */
const ShownAsSubtitleContext = createContext<number | null>(null);
export const ShownAsSubtitleProvider = ShownAsSubtitleContext.Provider;
export function useShownAsSubtitle(): number | null {
  return useContext(ShownAsSubtitleContext);
}

/** The Tab that holds the text around the page's code-driven parts: the first Tab with `hasCodeContent`. */
export function codeTab(page: CmsPage | null): CmsTab | null {
  return page?.tabs.find((t) => t.hasCodeContent) ?? null;
}

export function sectionsAt(page: CmsPage | null, placement: 'TOP' | 'BOTTOM', skipId: number | null = null): CmsSection[] {
  return codeTab(page)?.sections.filter((s) => s.placement === placement && s.id !== skipId) ?? [];
}

/**
 * The Tab bar of a section page whose Tabs are former sub-pages (BuiltInTabsPage, Requirement 17.5). Each Tab shows its
 * built-in page, and PageShell draws this bar between the title bar and the content.
 */
const TabBarSlotContext = createContext<ReactNode>(null);
export const TabBarSlotProvider = TabBarSlotContext.Provider;
export function useTabBarSlot(): ReactNode {
  return useContext(TabBarSlotContext);
}
// ---- document title and description from the page (design "Document title and description") ----

interface CmsMetaApi {
  /** The metadata the CMS gave for a router path, if any. */
  forPath: (path: string) => DocumentMetaValue | undefined;
  set: (path: string, value: DocumentMetaValue) => void;
}
const CmsMetaContext = createContext<CmsMetaApi | null>(null);

export function CmsMetaProvider({ children }: { children: ReactNode }) {
  const [entries, setEntries] = useState<Record<string, DocumentMetaValue>>({});
  const api = useMemo<CmsMetaApi>(
    () => ({
      forPath: (path) => entries[path],
      set: (path, value) =>
        setEntries((old) => (old[path]?.title === value.title && old[path]?.description === value.description ? old : { ...old, [path]: value })),
    }),
    [entries],
  );
  return <CmsMetaContext.Provider value={api}>{children}</CmsMetaContext.Provider>;
}

export function useCmsMeta(): CmsMetaApi | null {
  return useContext(CmsMetaContext);
}