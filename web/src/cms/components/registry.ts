import { lazy } from 'react';
import type { ComponentType, LazyExoticComponent } from 'react';
import { CAROUSEL_PRESETS } from './carousel/presets';
import type { CarouselConfig, StoredCarouselConfig } from './carousel/presets';
import type { StoredVideoConfig, VideoConfig } from './video/VideoRenderer';
import type { PdfConfig, StoredPdfConfig } from './pdf/types';
import type { DataTableConfig } from './table/types';

/** The props of a component's editor form (admin area only). */
export interface ComponentFormProps<S> {
  value: S;
  onChange: (value: S) => void;
  /** Prefix for element ids, so two forms on one screen do not clash. */
  idPrefix: string;
}

/**
 * One component type the website can show and edit (layout spec, Requirements 11.8 to 11.11). `type` is the
 * backend's name (`ComponentType.name()`). The renderer and the form are separate lazy chunks: a Visitor downloads
 * a renderer only when a page uses it, and forms load only in the admin area (Requirement 13.17).
 */
export interface ComponentEntry<S = unknown, P = unknown> {
  type: string;
  /** Shown in the "Add section" menu. */
  label: string;
  Renderer: LazyExoticComponent<ComponentType<{ config: P; label?: string }>>;
  Form: LazyExoticComponent<ComponentType<ComponentFormProps<S>>>;
  /** What a new section of this type starts with in the form. */
  defaultConfig: () => S;
  /** The stored configuration as the renderer takes it, for the admin preview; media ids become references. */
  toPreview: (stored: S) => P;
  /** True when the form holds enough to be saved (the backend checks it fully). */
  ready: (stored: S) => boolean;
}

/** The address of a media file, as the public form has it. The preview resolves it with the Editor's sign-in. */
const mediaRef = (id: number) => ({ id, kind: 'IMAGE', src: `/api/v1/media/${id}` });

const carousel: ComponentEntry<StoredCarouselConfig, CarouselConfig> = {
  type: 'CAROUSEL',
  label: 'Carousel of images',
  Renderer: lazy(() => import('./carousel/CarouselRenderer')),
  Form: lazy(() => import('../../admin/components/CarouselForm')),
  defaultConfig: () => ({ preset: 'GALLERY', autoplay: CAROUSEL_PRESETS.GALLERY.autoplayDefault, slides: [] }),
  toPreview: (stored) => ({ ...stored, slides: (stored.slides ?? []).map((s) => ({ ...s, image: mediaRef(s.image) })) }),
  ready: (stored) => (stored.slides ?? []).length > 0,
};

const video: ComponentEntry<StoredVideoConfig, VideoConfig> = {
  type: 'VIDEO',
  label: 'Video',
  Renderer: lazy(() => import('./video/VideoRenderer')),
  Form: lazy(() => import('../../admin/components/VideoForm')),
  defaultConfig: () => ({ video: null, autoplay: false, loop: false }),
  toPreview: (stored) => ({ ...stored, video: typeof stored.video === 'number' ? { id: stored.video, kind: 'VIDEO', src: `/api/v1/media/${stored.video}` } : null }),
  ready: (stored) => typeof stored.video === 'number',
};

const dataTable: ComponentEntry<DataTableConfig, DataTableConfig> = {
  type: 'DATA_TABLE',
  label: 'Table from Excel or CSV',
  Renderer: lazy(() => import('./table/DataTableRenderer')),
  Form: lazy(() => import('../../admin/components/DataTableForm')),
  defaultConfig: () => ({ columns: [], rows: [] }),
  toPreview: (stored) => stored,
  ready: (stored) => (stored.columns ?? []).length > 0,
};

const pdf: ComponentEntry<StoredPdfConfig, PdfConfig> = {
  type: 'PDF',
  label: 'PDF document',
  // the viewer and pdf.js load only on pages with a PDF section (Requirement 13.17)
  Renderer: lazy(() => import('./pdf/PdfRenderer')),
  Form: lazy(() => import('../../admin/components/PdfForm')),
  defaultConfig: () => ({ document: null, height: 'MEDIUM' }),
  toPreview: (stored) => ({ ...stored, document: typeof stored.document === 'number' ? { id: stored.document, kind: 'DOCUMENT', src: `/api/v1/media/${stored.document}` } : null }),
  ready: (stored) => typeof stored.document === 'number',
};

// To add a type: its backend `ComponentType` bean, then an entry here with its renderer, form and tests.
// eslint-disable-next-line @typescript-eslint/no-explicit-any
const ENTRIES: ComponentEntry<any, any>[] = [carousel, video, dataTable, pdf];

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export const componentTypes: readonly ComponentEntry<any, any>[] = ENTRIES;

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export function findComponent(type: string | undefined): ComponentEntry<any, any> | undefined {
  return ENTRIES.find((e) => e.type === type);
}
