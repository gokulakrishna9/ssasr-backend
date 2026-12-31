import { useCallback, useContext, useEffect, useRef, useState } from 'react';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import IconButton from '@mui/material/IconButton';
import Link from '@mui/material/Link';
import Skeleton from '@mui/material/Skeleton';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import ChevronLeftIcon from '@mui/icons-material/ChevronLeft';
import ChevronRightIcon from '@mui/icons-material/ChevronRight';
import DownloadIcon from '@mui/icons-material/Download';
import ZoomInIcon from '@mui/icons-material/ZoomIn';
import ZoomOutIcon from '@mui/icons-material/ZoomOut';
import { GlobalWorkerOptions, TextLayer, getDocument } from 'pdfjs-dist';
import type { PDFDocumentProxy } from 'pdfjs-dist';
// The worker is a hashed file of the build, so `worker-src 'self'` allows it (layout spec, Requirement 13.15).
import workerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';
import MissingFileNotice from '../../../components/MissingFileNotice';
import { ComponentPdfContext, PDF_HEIGHTS } from './types';
import type { ComponentPdfProps, PdfConfig, PdfHeight } from './types';

GlobalWorkerOptions.workerSrc = workerUrl;

const ZOOM_STEP = 0.25;
const MIN_ZOOM = 0.5;
const MAX_ZOOM = 3;

/**
 * A PDF inside the page (layout spec, Requirement 13.15), drawn with the core library of pdf.js only: no viewer
 * application and no PDF scripts. The current page is drawn to a canvas at the screen's pixel density, with the text
 * layer for selection and screen readers. Previous and Next, "Page 3 of 12", zoom, fit width and a download link.
 * The file is fetched from this site only; the public address answers ranges, so a large file loads in parts.
 */
export function PdfViewer({ src, title, height }: { src: string; title: string; height: PdfHeight }) {
  const [doc, setDoc] = useState<PDFDocumentProxy | null>(null);
  const [failed, setFailed] = useState(false);
  const [page, setPage] = useState(1);
  const [zoom, setZoom] = useState<number | 'fit'>('fit');
  const frame = useRef<HTMLDivElement>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const textLayer = useRef<HTMLDivElement>(null);

  useEffect(() => {
    // only addresses of this site (Requirement 13.15)
    if (!src.startsWith('/')) {
      setFailed(true);
      return undefined;
    }
    let cancelled = false;
    setDoc(null);
    setFailed(false);
    setPage(1);
    const task = getDocument({ url: src, enableXfa: false, withCredentials: false });
    task.promise.then(
      (d) => (cancelled ? void d.loadingTask.destroy() : setDoc(d)),
      () => !cancelled && setFailed(true),
    );
    return () => {
      cancelled = true;
      void task.destroy();
    };
  }, [src]);

  const draw = useCallback(async () => {
    if (!doc || !canvas.current || !frame.current) return;
    const p = await doc.getPage(page);
    const base = p.getViewport({ scale: 1 });
    const available = Math.max(200, frame.current.clientWidth - 16);
    const scale = zoom === 'fit' ? available / base.width : zoom;
    const viewport = p.getViewport({ scale });
    const ratio = window.devicePixelRatio || 1;
    const c = canvas.current;
    c.width = Math.floor(viewport.width * ratio);
    c.height = Math.floor(viewport.height * ratio);
    c.style.width = `${Math.floor(viewport.width)}px`;
    c.style.height = `${Math.floor(viewport.height)}px`;
    await p.render({ canvas: c, viewport, transform: ratio === 1 ? undefined : [ratio, 0, 0, ratio, 0, 0] }).promise;
    const layer = textLayer.current;
    if (layer) {
      layer.replaceChildren();
      layer.style.width = c.style.width;
      layer.style.height = c.style.height;
      layer.style.setProperty('--scale-factor', String(scale));
      await new TextLayer({ textContentSource: p.streamTextContent(), container: layer, viewport }).render();
    }
  }, [doc, page, zoom]);

  useEffect(() => {
    void draw().catch(() => setFailed(true));
  }, [draw]);

  if (failed) {
    return (
      <Box>
        <MissingFileNotice kind="document" title={title} />
        <Typography variant="body2" sx={{ mt: 1 }}>
          The document cannot be shown here. <Link href={src}>Download it</Link>.
        </Typography>
      </Box>
    );
  }
  const pages = doc?.numPages ?? 0;
  const currentZoom = zoom === 'fit' ? null : zoom;
  return (
    <Box role="region" aria-label={`PDF document: ${title}`} data-pdf-viewer="">
      <Stack direction="row" spacing={0.5} alignItems="center" useFlexGap flexWrap="wrap" sx={{ mb: 1 }}>
        <IconButton aria-label="Previous page" size="small" onClick={() => setPage((n) => Math.max(1, n - 1))} disabled={page <= 1}>
          <ChevronLeftIcon fontSize="small" />
        </IconButton>
        <Typography variant="body2" aria-live="polite" sx={{ minWidth: 96, textAlign: 'center' }}>
          {pages ? `Page ${page} of ${pages}` : 'Loading...'}
        </Typography>
        <IconButton aria-label="Next page" size="small" onClick={() => setPage((n) => Math.min(pages, n + 1))} disabled={!pages || page >= pages}>
          <ChevronRightIcon fontSize="small" />
        </IconButton>
        <IconButton aria-label="Zoom out" size="small" onClick={() => setZoom((z) => Math.max(MIN_ZOOM, (z === 'fit' ? 1 : z) - ZOOM_STEP))} disabled={currentZoom !== null && currentZoom <= MIN_ZOOM}>
          <ZoomOutIcon fontSize="small" />
        </IconButton>
        <IconButton aria-label="Zoom in" size="small" onClick={() => setZoom((z) => Math.min(MAX_ZOOM, (z === 'fit' ? 1 : z) + ZOOM_STEP))} disabled={currentZoom !== null && currentZoom >= MAX_ZOOM}>
          <ZoomInIcon fontSize="small" />
        </IconButton>
        <Button size="small" onClick={() => setZoom('fit')} disabled={zoom === 'fit'}>
          Fit width
        </Button>
        <Button size="small" component="a" href={src} startIcon={<DownloadIcon fontSize="small" />} sx={{ ml: 'auto' }}>
          Download
        </Button>
      </Stack>
      <Box ref={frame} sx={{ height: PDF_HEIGHTS[height], overflow: 'auto', bgcolor: 'grey.200', borderRadius: 1, p: 1, boxSizing: 'border-box' }} tabIndex={0} role="group" aria-label={`Page ${page} of ${title}`}>
        {!doc && <Skeleton variant="rectangular" sx={{ width: '100%', height: '100%' }} />}
        <Box sx={{ position: 'relative', mx: 'auto', width: 'fit-content', display: doc ? 'block' : 'none', bgcolor: 'common.white', boxShadow: 1 }}>
          <canvas ref={canvas} aria-hidden />
          <Box
            ref={textLayer}
            className="textLayer"
            sx={{
              position: 'absolute',
              inset: 0,
              overflow: 'hidden',
              lineHeight: 1,
              // the text is transparent over the drawn page: it is there to be selected and read out
              '& span, & br': { color: 'transparent', position: 'absolute', whiteSpace: 'pre', cursor: 'text', transformOrigin: '0% 0%' },
              '& ::selection': { bgcolor: 'rgba(0, 100, 255, 0.25)' },
            }}
          />
        </Box>
      </Box>
    </Box>
  );
}

/** On the website: the viewer, or "Document missing" when the document may not be shown (Requirement 13.16). */
function PublicPdf({ document, title, height }: ComponentPdfProps) {
  if (!document) return <MissingFileNotice kind="document" title={title} />;
  return <PdfViewer src={document.src} title={document.title || title} height={height} />;
}

/** A PDF section (layout spec, Requirements 13.15 and 13.16). This chunk loads only on pages that have one. */
export default function PdfRenderer({ config, label }: { config: PdfConfig; label?: string }) {
  const Pdf = useContext(ComponentPdfContext) ?? PublicPdf;
  return <Pdf document={config.document ?? null} title={config.document?.title || label || 'Document'} height={PDF_HEIGHTS[config.height] ? config.height : 'MEDIUM'} />;
}
