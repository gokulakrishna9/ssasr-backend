import { useState } from 'react';
import AppBar from '@mui/material/AppBar';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import Toolbar from '@mui/material/Toolbar';
import Typography from '@mui/material/Typography';
import { useQuery } from '@tanstack/react-query';
import CmsSection from '../../cms/CmsSection';
import type { CmsSection as PublicSection, CmsTab } from '../../cms/api/pages';
import PageContainer from '../../components/PageContainer';
import PageTitle from '../../components/PageTitle';
import { getMedia } from '../api/endpoints';
import type { PageDetail } from '../api/types';
import useAuthedImage from '../common/useAuthedImage';
import type { SectionDraft } from './drafts';

function PreviewImage({ mediaId }: { mediaId: number }) {
  const media = useQuery({ queryKey: ['media', mediaId], queryFn: () => getMedia(mediaId) });
  const src = useAuthedImage(media.data?.adminUrl);
  if (!media.data) return null;
  return (
    <Box component="figure" sx={{ m: 0, my: 2 }}>
      {src && <Box component="img" src={src} alt={media.data.altText ?? ''} sx={{ maxWidth: '100%', height: 'auto', display: 'block', outline: media.data.copyrightCleared ? 0 : '3px dashed', outlineColor: 'warning.main' }} />}
      {!media.data.copyrightCleared && (
        <Typography variant="caption" color="warning.dark" component="p">
          Not cleared: visitors will not see this image.
        </Typography>
      )}
      {(media.data.caption || media.data.credit) && (
        <Typography component="figcaption" variant="body2" sx={{ color: 'text.secondary', mt: 1 }}>
          {[media.data.caption, media.data.credit].filter(Boolean).join(' - ')}
        </Typography>
      )}
    </Box>
  );
}

const imageRenderer = (attrs: Record<string, unknown>, key: number) =>
  typeof attrs.mediaId === 'number' ? <PreviewImage key={key} mediaId={attrs.mediaId} /> : null;

/** What a visitor would see, with the unsaved changes (Requirement 9.8): visible tabs and visible sections only. */
export function previewTabs(detail: PageDetail, drafts: Map<number, SectionDraft>): CmsTab[] {
  return detail.tabs
    .filter((t) => t.visible)
    .map((t) => {
      const sections: PublicSection[] = t.sections
        .map((s) => {
          const d = drafts.get(s.id);
          return { id: s.id, placement: d?.placement ?? s.placement, heading: (d ? d.heading.trim() : s.heading) || undefined, body: d?.body ?? s.body, visible: d?.visible ?? s.visible, sortOrder: s.sortOrder };
        })
        .filter((s) => s.visible)
        .sort((a, b) => (a.placement === b.placement ? a.sortOrder - b.sortOrder : a.placement === 'TOP' ? -1 : 1))
        .map(({ id, placement, heading, body }) => ({ id, placement, heading, body }));
      return { slug: t.slug, title: t.title, hasCodeContent: t.hasCodeContent, sections };
    })
    .filter((t) => t.sections.length > 0 || t.hasCodeContent);
}

export default function PagePreview({ detail, drafts, open, onClose }: { detail: PageDetail; drafts: Map<number, SectionDraft>; open: boolean; onClose: () => void }) {
  const tabs = previewTabs(detail, drafts);
  const [slug, setSlug] = useState<string | null>(null);
  const selected = tabs.find((t) => t.slug === slug) ?? tabs[0];
  return (
    <Dialog open={open} onClose={onClose} fullScreen aria-labelledby="preview-title">
      <AppBar position="sticky" color="default" elevation={1}>
        <Toolbar sx={{ gap: 2 }}>
          <Typography id="preview-title" sx={{ flex: 1 }}>
            Preview of {detail.page.path}, with unsaved changes. Visitors see this once the changes are saved and the page is published.
          </Typography>
          <Button variant="contained" onClick={onClose}>
            Close preview
          </Button>
        </Toolbar>
      </AppBar>
      <Box>
        <PageTitle title={detail.page.title} breadcrumbs={[{ label: 'Home', path: '/' }, { label: detail.page.title }]} />
        <PageContainer sx={{ py: 3 }}>
          {tabs.length > 1 && (
            <Tabs value={selected?.slug ?? false} onChange={(_, s: string) => setSlug(s)} aria-label="Page tabs" sx={{ mb: 2 }}>
              {tabs.map((t) => <Tab key={t.slug} value={t.slug} label={t.title} />)}
            </Tabs>
          )}
          {selected?.hasCodeContent && (
            <Typography variant="body2" color="text.secondary" sx={{ mb: 2, fontStyle: 'italic' }}>
              This tab also shows parts that are built in code. In the preview, the sections before them come first, then the sections after them.
            </Typography>
          )}
          {selected?.sections.map((s) => <CmsSection key={s.id} section={s} imageRenderer={imageRenderer} />)}
          {!selected && <Typography color="text.secondary">Nothing on this page is visible to visitors.</Typography>}
        </PageContainer>
      </Box>
    </Dialog>
  );
}