import { Suspense, lazy, useLayoutEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import AppBar from '@mui/material/AppBar';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Toolbar from '@mui/material/Toolbar';
import Typography from '@mui/material/Typography';
import { useQuery } from '@tanstack/react-query';
import type { CmsSection as PublicSection, CmsTab } from '../../cms/api/pages';
import { TabContent } from '../../cms/CmsTabSections';
import { ComponentImageProvider } from '../../cms/components/ComponentImage';
import type { ComponentImageProps } from '../../cms/components/ComponentImage';
import { findComponent } from '../../cms/components/registry';
import { ComponentVideoProvider } from '../../cms/components/video/VideoRenderer';
import { ComponentPdfProvider, PDF_HEIGHTS } from '../../cms/components/pdf/types';
import type { ComponentPdfProps } from '../../cms/components/pdf/types';
import type { ComponentVideoProps } from '../../cms/components/video/VideoRenderer';
import MissingFileNotice from '../../components/MissingFileNotice';
import VideoPlayer from '../../components/VideoPlayer';
import { LayoutPreviewProvider } from '../../cms/layout/LayoutPreviewContext';
import TabBar from '../../cms/layout/TabBar';
import type { Breakpoint, TabStyle } from '../../cms/layout/types';
import PageContainer from '../../components/PageContainer';
import PageTitle from '../../components/PageTitle';
import { navigationData } from '../../data/navigation';
import { LAYOUT, LEFT_NAV } from '../../layout/tokens';
import { findSection } from '../../utils/navSection';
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

/** A component's image in the preview: fetched with the Editor's sign-in, marked when visitors will not see it. */
export function PreviewComponentImage({ image, sx, fallbackAlt = '' }: ComponentImageProps) {
  const media = useQuery({ queryKey: ['media', image.id], queryFn: () => getMedia(image.id) });
  const src = useAuthedImage(media.data?.adminUrl);
  if (!src) return <Box sx={[{ bgcolor: 'grey.200', aspectRatio: '4 / 3' }, ...(Array.isArray(sx) ? sx : [sx])]} />;
  const uncleared = media.data ? !media.data.copyrightCleared : false;
  return (
    <Box
      component="img"
      src={src}
      alt={media.data?.altText ?? fallbackAlt}
      title={uncleared ? 'Not cleared: visitors will not see this image.' : undefined}
      sx={[...(Array.isArray(sx) ? sx : [sx]), uncleared && { outline: '3px dashed', outlineColor: 'warning.main', outlineOffset: '-3px' }]}
    />
  );
}

/** A video section in the preview: the player once the video is cleared, otherwise what visitors will see. */
function PreviewComponentVideo({ video, title, autoplay, loop }: ComponentVideoProps) {
  const media = useQuery({ queryKey: ['media', video?.id], queryFn: () => getMedia(video!.id), enabled: Boolean(video) });
  const m = media.data;
  if (!video) return <MissingFileNotice kind="video" title={title} />;
  if (!m) return <Box sx={{ aspectRatio: '16 / 9', bgcolor: 'grey.200' }} />;
  if (!m.copyrightCleared || !m.url) {
    return (
      <Box>
        <MissingFileNotice kind="video" title={m.title || title} sx={{ outline: '3px dashed', outlineColor: 'warning.main' }} />
        <Typography variant="caption" color="warning.dark" component="p">
          Not cleared: visitors see "Video missing" until an admin clears this video.
        </Typography>
      </Box>
    );
  }
  return <VideoPlayer title={m.title || title} showTitle={false} media={{ src: m.url, title: m.title ?? undefined }} autoplay={autoplay} loop={loop} sx={{ my: 0 }} />;
}

const PreviewPdfViewer = lazy(() => import('../../cms/components/pdf/PdfRenderer').then((m) => ({ default: m.PdfViewer })));

/** A PDF section in the preview: the viewer once the document is cleared, otherwise what visitors will see. */
function PreviewComponentPdf({ document, title, height }: ComponentPdfProps) {
  const media = useQuery({ queryKey: ['media', document?.id], queryFn: () => getMedia(document!.id), enabled: Boolean(document) });
  const m = media.data;
  if (!document) return <MissingFileNotice kind="document" title={title} />;
  if (!m) return <Box sx={{ height: PDF_HEIGHTS[height], bgcolor: 'grey.200' }} />;
  if (!m.copyrightCleared || !m.url) {
    return (
      <Box>
        <MissingFileNotice kind="document" title={m.title || title} sx={{ outline: '3px dashed', outlineColor: 'warning.main' }} />
        <Typography variant="caption" color="warning.dark" component="p">
          Not cleared: visitors see "Document missing" until an admin clears this document.
        </Typography>
      </Box>
    );
  }
  return (
    <Suspense fallback={<Box sx={{ height: PDF_HEIGHTS[height], bgcolor: 'grey.200' }} />}>
      <PreviewPdfViewer src={m.url} title={m.title || title} height={height} />
    </Suspense>
  );
}

/** A section's component in its public form, from the draft when there is one (layout spec, Requirement 11.11). */
function previewComponent(component: { type: string; config: unknown } | null | undefined) {
  if (!component) return undefined;
  const entry = findComponent(component.type);
  return { type: component.type, config: entry ? entry.toPreview(component.config) : component.config };
}

/** What a visitor would see, with the unsaved changes (Requirement 9.8): visible tabs and visible sections only. */
export function previewTabs(detail: PageDetail, drafts: Map<number, SectionDraft>): CmsTab[] {
  return detail.tabs
    .filter((t) => t.visible)
    .map((t) => {
      const sections: PublicSection[] = t.sections
        .map((s) => {
          const d = drafts.get(s.id);
          const component = s.kind === 'COMPONENT' ? previewComponent(d?.component ?? s.component) : undefined;
          return {
            id: s.id,
            placement: d?.placement ?? s.placement,
            heading: (d ? d.heading.trim() : s.heading) || undefined,
            body: component ? undefined : (d?.body ?? s.body ?? undefined),
            layout: d?.layout ?? s.layout,
            visible: d?.visible ?? s.visible,
            sortOrder: s.sortOrder,
            component,
          };
        })
        .filter((s) => s.visible)
        .sort((a, b) => (a.placement === b.placement ? a.sortOrder - b.sortOrder : a.placement === 'TOP' ? -1 : 1))
        .map(({ id, placement, heading, body, layout, component }): PublicSection =>
          component ? { id, placement, heading, layout, kind: 'COMPONENT', component } : { id, placement, heading, body, layout },
        );
      return { slug: t.slug, title: t.title, hasCodeContent: t.hasCodeContent, sections };
    })
    .filter((t) => t.sections.length > 0 || t.hasCodeContent);
}

/** The three screen sizes of the preview (layout spec, Requirement 10.3), with the breakpoint the grid uses. */
export const PREVIEW_SIZES = [
  { id: 'phone', label: 'Phone', width: 375, breakpoint: 'xs' },
  { id: 'tablet', label: 'Tablet', width: 768, breakpoint: 'sm' },
  { id: 'desktop', label: 'Desktop', width: LAYOUT.stageWidth, breakpoint: 'lg' },
] as const satisfies readonly { id: string; label: string; width: number; breakpoint: Breakpoint }[];
type PreviewSize = (typeof PREVIEW_SIZES)[number];

/**
 * A frame of the chosen screen width, scaled down to fit the dialog. MUI breakpoints follow the browser window, so the
 * grid and the tab bar take the size from LayoutPreviewContext instead.
 */
export function ScaledFrame({ width, children }: { width: number; children: ReactNode }) {
  const outer = useRef<HTMLDivElement>(null);
  const inner = useRef<HTMLDivElement>(null);
  const [scale, setScale] = useState(1);
  const [height, setHeight] = useState(0);
  useLayoutEffect(() => {
    const measure = () => {
      const available = outer.current?.clientWidth ?? width;
      setScale(Math.min(1, available / width));
      setHeight(inner.current?.offsetHeight ?? 0);
    };
    measure();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(measure);
    if (outer.current) observer.observe(outer.current);
    if (inner.current) observer.observe(inner.current);
    return () => observer.disconnect();
  }, [width]);
  return (
    <Box ref={outer} sx={{ width: '100%', overflow: 'hidden', height: height ? height * scale : 'auto' }}>
      <Box ref={inner} data-preview-frame="" data-preview-width={width} sx={{ width, transform: `scale(${scale})`, transformOrigin: 'top left', bgcolor: 'background.default', boxShadow: 1, position: 'relative' }}>
        {children}
      </Box>
    </Box>
  );
}

function Placeholder({ label, sx }: { label: string; sx: object }) {
  return (
    <Box aria-hidden sx={{ bgcolor: 'grey.200', color: 'text.secondary', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 14, ...sx }}>
      {label}
    </Box>
  );
}

export default function PagePreview({ detail, drafts, open, onClose }: { detail: PageDetail; drafts: Map<number, SectionDraft>; open: boolean; onClose: () => void }) {
  const tabs = previewTabs(detail, drafts);
  const [slug, setSlug] = useState<string | null>(null);
  const [size, setSize] = useState<PreviewSize>(PREVIEW_SIZES[2]);
  const selected = tabs.find((t) => t.slug === slug) ?? tabs[0];
  const tabStyle: TabStyle = detail.page.tabStyle ?? 'STANDARD';
  const desktop = size.id === 'desktop';
  const side = tabStyle === 'SIDE' && desktop;
  const hasLeftNav = desktop && Boolean(findSection(navigationData, detail.page.path));
  const bar = tabs.length > 1 && <TabBar tabs={tabs} value={selected?.slug ?? false} onChange={setSlug} tabStyle={tabStyle} vertical={side} />;
  const content = (
    <>
      {selected?.hasCodeContent && (
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2, fontStyle: 'italic' }}>
          This tab also shows parts that are built in code. In the preview, the sections before them come first, then the sections after them.
        </Typography>
      )}
      <TabContent tab={selected} imageRenderer={imageRenderer} />
      {!selected && <Typography color="text.secondary">Nothing on this page is visible to visitors.</Typography>}
    </>
  );
  return (
    <Dialog open={open} onClose={onClose} fullScreen aria-labelledby="preview-title">
      <AppBar position="sticky" color="default" elevation={1}>
        <Toolbar sx={{ gap: 2, flexWrap: 'wrap' }}>
          <Typography id="preview-title" sx={{ flex: 1, minWidth: 240 }}>
            Preview of {detail.page.path}, with unsaved changes. Visitors see this once the changes are saved and the page is published.
          </Typography>
          <ToggleButtonGroup size="small" exclusive value={size.id} aria-label="Screen size of the preview"
            onChange={(_, id: string | null) => { const next = PREVIEW_SIZES.find((s) => s.id === id); if (next) setSize(next); }}>
            {PREVIEW_SIZES.map((s) => (
              <ToggleButton key={s.id} value={s.id} aria-label={`${s.label}, ${s.width} pixels wide`}>
                {s.label}
              </ToggleButton>
            ))}
          </ToggleButtonGroup>
          <Button variant="contained" onClick={onClose}>
            Close preview
          </Button>
        </Toolbar>
      </AppBar>
      <Box sx={{ p: 2, bgcolor: 'grey.100' }}>
        <ScaledFrame width={size.width}>
          <LayoutPreviewProvider value={size.breakpoint}>
          <ComponentImageProvider value={PreviewComponentImage}>
          <ComponentVideoProvider value={PreviewComponentVideo}>
          <ComponentPdfProvider value={PreviewComponentPdf}>
            {desktop && <Placeholder label="Site header" sx={{ height: LAYOUT.headerBudget }} />}
            <Box sx={{ display: 'flex', alignItems: 'flex-start' }}>
              {hasLeftNav && <Placeholder label="Section navigation" sx={{ width: LEFT_NAV.width, flex: `0 0 ${LEFT_NAV.width}px`, alignSelf: 'stretch' }} />}
              <Box sx={{ flex: 1, minWidth: 0 }}>
                <PageTitle title={detail.page.title} breadcrumbs={[{ label: 'Home', path: '/' }, { label: detail.page.title }]} />
                <PageContainer sx={{ py: 3 }}>
                  {bar && side ? (
                    <Box sx={{ display: 'flex', gap: 3, alignItems: 'flex-start' }}>
                      <Box sx={{ flex: '0 0 auto' }}>{bar}</Box>
                      <Box sx={{ flex: 1, minWidth: 0 }}>{content}</Box>
                    </Box>
                  ) : (
                    <>
                      {bar}
                      {content}
                    </>
                  )}
                </PageContainer>
              </Box>
            </Box>
            {desktop && (
              <Box data-screen-end="" aria-hidden sx={{ position: 'absolute', left: 0, right: 0, top: LAYOUT.stageHeight, borderTop: '3px dashed', borderColor: 'warning.main', pointerEvents: 'none' }}>
                <Typography variant="caption" sx={{ position: 'absolute', right: 8, top: 4, bgcolor: 'warning.light', px: 1, borderRadius: 1 }}>
                  End of a 1920 x 1080 screen
                </Typography>
              </Box>
            )}
          </ComponentPdfProvider>
          </ComponentVideoProvider>
          </ComponentImageProvider>
          </LayoutPreviewProvider>
        </ScaledFrame>
        {desktop && (
          <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
            The header and section navigation are shown as grey boxes of their usual size. The layout check of the website is the exact measure.
          </Typography>
        )}
      </Box>
    </Dialog>
  );
}
