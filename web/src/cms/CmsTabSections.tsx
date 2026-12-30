import Box from '@mui/material/Box';
import useMediaQuery from '@mui/material/useMediaQuery';
import { useTheme } from '@mui/material/styles';
import { useSearchParams } from 'react-router-dom';
import type { CmsPage, CmsTab } from './api/pages';
import { useShownAsSubtitle } from './CmsContext';
import { usePreviewBreakpoint } from './layout/LayoutPreviewContext';
import SectionGrid from './layout/SectionGrid';
import TabBar from './layout/TabBar';
import type { ImageRenderer } from './richtext/RichText';

/** The TOP and then the BOTTOM sections of a tab, each placement on its own grid (layout spec, Requirement 9.1). */
export function TabContent({ tab, skipId = null, imageRenderer }: { tab: CmsTab | undefined; skipId?: number | null; imageRenderer?: ImageRenderer }) {
  const sections = (tab?.sections ?? []).filter((s) => s.id !== skipId);
  return (
    <>
      <SectionGrid sections={sections.filter((s) => s.placement === 'TOP')} imageRenderer={imageRenderer} />
      <SectionGrid sections={sections.filter((s) => s.placement === 'BOTTOM')} imageRenderer={imageRenderer} />
    </>
  );
}

/** True when a SIDE tab bar is drawn vertically: md and wider, or the preview showing such a screen (Requirement 9.5). */
export function useSideBar(tabStyle: CmsPage['tabStyle']): boolean {
  const theme = useTheme();
  const mdUp = useMediaQuery(theme.breakpoints.up('md'));
  const preview = usePreviewBreakpoint();
  if (tabStyle !== 'SIDE') return false;
  return preview ? preview === 'md' || preview === 'lg' : mdUp;
}

/** The Sections of the selected Tab, with a Tab bar only when the page has more than one Tab (`?tab=<slug>`). */
export default function CmsTabSections({ page }: { page: CmsPage }) {
  const [params, setParams] = useSearchParams();
  const subtitleId = useShownAsSubtitle();
  const tabStyle = page.tabStyle ?? 'STANDARD';
  const side = useSideBar(tabStyle);
  const selected = page.tabs.find((t) => t.slug === params.get('tab')) ?? page.tabs[0];
  const select = (slug: string) => {
    const next = new URLSearchParams(params);
    if (slug === page.tabs[0].slug) next.delete('tab');
    else next.set('tab', slug);
    setParams(next);
  };
  const bar = page.tabs.length > 1 && (
    <TabBar tabs={page.tabs} value={selected?.slug ?? false} onChange={select} tabStyle={tabStyle} vertical={side} />
  );
  const content = <TabContent tab={selected} skipId={subtitleId} />;
  if (bar && side) {
    return (
      <Box sx={{ display: 'flex', gap: 3, alignItems: 'flex-start' }}>
        <Box sx={{ flex: '0 0 auto', position: 'sticky', top: 16 }}>{bar}</Box>
        <Box sx={{ flex: 1, minWidth: 0 }}>{content}</Box>
      </Box>
    );
  }
  return (
    <>
      {bar}
      {content}
    </>
  );
}
