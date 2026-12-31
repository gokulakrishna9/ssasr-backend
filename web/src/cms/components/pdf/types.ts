import { createContext } from 'react';
import type { ComponentType } from 'react';
import type { PublicMediaRef } from '../carousel/presets';

/** Kept apart from the viewer, so the admin preview can use these without loading pdf.js. */
export type PdfHeight = 'SHORT' | 'MEDIUM' | 'TALL';

/** The configuration as stored (`D` = a media id) or as served (a public reference, or null when it may not be shown). */
export interface PdfConfig<D = PublicMediaRef | null> {
  document: D;
  height: PdfHeight;
}

export type StoredPdfConfig = PdfConfig<number | null>;

/** The height of the viewer's page area, in px. */
export const PDF_HEIGHTS: Record<PdfHeight, number> = { SHORT: 480, MEDIUM: 720, TALL: 960 };

export interface ComponentPdfProps {
  document: PublicMediaRef | null;
  title: string;
  height: PdfHeight;
}

/** How a component draws its document. Null on the website (the viewer); the admin preview provides its own. */
export const ComponentPdfContext = createContext<ComponentType<ComponentPdfProps> | null>(null);
export const ComponentPdfProvider = ComponentPdfContext.Provider;
