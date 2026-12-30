import type { ReactNode } from 'react';
import Box from '@mui/material/Box';
import Container from '@mui/material/Container';
import type { ContainerProps } from '@mui/material/Container';
import Typography from '@mui/material/Typography';
import PageTitle from '../PageTitle';
import PageContainer from '../PageContainer';
import { ShownAsSubtitleProvider, subtitleSection, useCmsPage, useTabBarSlot } from '../../cms/CmsContext';
import CmsTabSections from '../../cms/CmsTabSections';
import RichText from '../../cms/richtext/RichText';
import type { WithSx } from '../../layout/types';

export interface PageShellCrumb {
  label: string;
  to?: string;
}

export interface PageShellProps extends WithSx {
  title: string;
  subtitle?: string;
  breadcrumbs?: PageShellCrumb[];
  children?: ReactNode;
  maxWidth?: ContainerProps['maxWidth'];
}

/**
 * Page layout for BioPhoton pages: shared title bar (PageTitle), optional subtitle, then content.
 *
 * When the page comes from the CMS (CmsPageRoute), the title is the CMS title and, if this page has a subtitle, the
 * subtitle is the page's first Section (see `subtitleSection`). A page without code-driven parts then shows its
 * Sections in place of `children`; a page with them keeps `children`, which take their text from the CMS through
 * CmsOr and CmsSections. The breadcrumbs stay as the page defines them.
 */
export default function PageShell({ title, subtitle, breadcrumbs, children, maxWidth = false, sx }: PageShellProps) {
  const cms = useCmsPage();
  // On a section page, the Tab bar of its former sub-pages sits right under the title bar (Requirement 17.5).
  const tabBar = useTabBarSlot();
  const crumbs = (breadcrumbs ?? []).map((c) => ({ label: c.label, path: c.to }));
  const cmsSubtitle = cms && subtitle ? subtitleSection(cms) : null;
  const hasCode = cms ? cms.tabs.some((t) => t.hasCodeContent) : true;
  const content = (
    <Box pt={tabBar ? 0 : 4} pb={8}>
      {tabBar}
      {cmsSubtitle ? (
        <Typography variant="subtitle1" component="div" color="text.secondary" sx={{ mb: 3, '& p': { m: 0, color: 'inherit', textAlign: 'inherit' } }} data-card-exempt="page subtitle">
          <RichText doc={cmsSubtitle.body} />
        </Typography>
      ) : (
        subtitle && !cms && (
          <Typography variant="subtitle1" color="text.secondary" sx={{ mb: 3 }} data-card-exempt="page subtitle">
            {subtitle}
          </Typography>
        )
      )}
      {cms && !hasCode ? <CmsTabSections page={cms} /> : children}
    </Box>
  );
  return (
    <ShownAsSubtitleProvider value={cmsSubtitle?.id ?? null}>
      <Box sx={sx}>
        <PageTitle title={cms?.title ?? title} breadcrumbs={crumbs} />
        {maxWidth === false ? <PageContainer>{content}</PageContainer> : <Container maxWidth={maxWidth}>{content}</Container>}
      </Box>
    </ShownAsSubtitleProvider>
  );
}