import { Fragment } from 'react';
import type { ComponentType } from 'react';
import { useSearchParams } from 'react-router-dom';
import PageShell from '../components/biophoton/PageShell';
import type { CmsPage, CmsTab } from './api/pages';
import { interleavedPaths, tabKey, usesBuiltInLayout } from './builtInLayout';
import { builtInTabComponent, builtInTabsOf } from './builtInTabs';
import { CmsPageProvider, TabBarSlotProvider, useCmsPage } from './CmsContext';
import TabBar from './layout/TabBar';

/** Whether a CMS Tab shows its built-in page: the backend's answer, or the website's lists without one (Requirement 17.10). */
function showsBuiltIn(page: CmsPage, tab: CmsTab): boolean {
  if (typeof tab.builtInLayout === 'boolean') return tab.builtInLayout;
  const key = tabKey(page.path, tab.slug);
  return usesBuiltInLayout(key) || interleavedPaths.has(key);
}

/**
 * The page as the built-in page components expect it: one page with this Tab only, titled with the sub-page's title.
 * PageShell then shows the Tab's subtitle and Sections, and CmsOr and CmsSections find the Tab's text.
 */
function asSubPage(page: CmsPage, tab: CmsTab): CmsPage {
  return { ...page, title: tab.pageTitle?.trim() || tab.title, tabs: [tab] };
}

/**
 * A BioPhoton section page (`/biophoton/about`): its former sub-pages as Tabs, `?tab=<slug>`, the first selected by
 * default (Requirement 17.5, 17.6). Each Tab shows the page component of its sub-page:
 *
 * - without a CMS answer, with the built-in text (Requirement 17.11);
 * - with one, the CMS Tabs in their order, each from its Sections, or the built-in page while the Tab keeps its built-in
 *   layout (17.10). A Tab that an Editor added has no component and shows its Sections in the BioPhoton page frame.
 */
export default function BuiltInTabsPage({ sectionPath }: { sectionPath: string }) {
  // CmsPageRoute renders this page inside the CMS answer for the section page, or without one.
  const cms = useCmsPage();
  const [params, setParams] = useSearchParams();
  const builtIn = builtInTabsOf(sectionPath);
  const tabs: { slug: string; title: string }[] = cms ? cms.tabs : builtIn;
  const selected = tabs.find((t) => t.slug === params.get('tab')) ?? tabs[0];
  if (!selected) return null;

  const select = (slug: string) => {
    const next = new URLSearchParams(params);
    if (slug === tabs[0].slug) next.delete('tab');
    else next.set('tab', slug);
    setParams(next);
  };
  const bar = tabs.length > 1 && (
    <TabBar tabs={tabs} value={selected.slug} onChange={select} tabStyle={cms?.tabStyle === 'PILLS' ? 'PILLS' : 'STANDARD'} dense />
  );
  const Component: ComponentType | undefined = builtInTabComponent(sectionPath, selected.slug);
  const cmsTab = cms?.tabs.find((t) => t.slug === selected.slug);

  let content;
  if (!cms || !cmsTab) {
    content = Component ? (
      <CmsPageProvider value={null}>
        <Component />
      </CmsPageProvider>
    ) : null;
  } else if (Component && showsBuiltIn(cms, cmsTab)) {
    content = (
      <CmsPageProvider value={null}>
        <Component />
      </CmsPageProvider>
    );
  } else {
    const page = asSubPage(cms, cmsTab);
    content = <CmsPageProvider value={page}>{Component ? <Component /> : <PageShell title={page.title} />}</CmsPageProvider>;
  }
  return (
    <TabBarSlotProvider value={bar || null}>
      <Fragment key={selected.slug}>{content}</Fragment>
    </TabBarSlotProvider>
  );
}
