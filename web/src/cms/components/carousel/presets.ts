/**
 * The pre-configured carousels (layout spec, Requirement 11.13 to 11.16; owner, Q8). Each preset is defined here in
 * one place; the backend only knows the names (`CarouselComponent.Preset`).
 */
export type CarouselPreset = 'HERO' | 'GALLERY' | 'CARDS' | 'THUMBNAILS';

/** A media file as a Visitor gets it (`PublicComponentAssembler`). */
export interface PublicMediaRef {
  id: number;
  kind: string;
  src: string;
  alt?: string;
  credit?: string;
  /** The name of a video or document. */
  title?: string;
  width?: number;
  height?: number;
  /** A video's poster image, when it is cleared too. */
  poster?: string;
}

export interface CarouselSlide<I> {
  image: I;
  caption?: string;
  link?: string;
}

/** The configuration as stored (`I` = a media id) or as served (`I` = a public media reference). */
export interface CarouselConfig<I = PublicMediaRef> {
  preset: CarouselPreset;
  autoplay: boolean;
  intervalSeconds?: number;
  slides: CarouselSlide<I>[];
}

export type StoredCarouselConfig = CarouselConfig<number>;

export interface CarouselPresetSpec {
  /** Shown in the editor. */
  label: string;
  /** Share of the row one slide takes, below `md` and from `md`. */
  slideBasis: { xs: string; md: string };
  caption: 'over' | 'below';
  thumbnails: boolean;
  /** The autoplay switch when an Editor picks this preset. */
  autoplayDefault: boolean;
  /** Width / height of the image area. */
  aspectRatio: string;
}

export const CAROUSEL_PRESETS: Record<CarouselPreset, CarouselPresetSpec> = {
  HERO: { label: 'Hero: one wide image, caption over it', slideBasis: { xs: '100%', md: '100%' }, caption: 'over', thumbnails: false, autoplayDefault: true, aspectRatio: '21 / 9' },
  GALLERY: { label: 'Gallery: three images at a time on big screens', slideBasis: { xs: '100%', md: '33.3333%' }, caption: 'below', thumbnails: false, autoplayDefault: true, aspectRatio: '4 / 3' },
  CARDS: { label: 'Cards: one image at a time, caption below', slideBasis: { xs: '100%', md: '100%' }, caption: 'below', thumbnails: false, autoplayDefault: false, aspectRatio: '16 / 10' },
  THUMBNAILS: { label: 'Thumbnails: one image with a row of small ones to pick from', slideBasis: { xs: '100%', md: '100%' }, caption: 'below', thumbnails: true, autoplayDefault: false, aspectRatio: '16 / 10' },
};

export const CAROUSEL_PRESET_NAMES = Object.keys(CAROUSEL_PRESETS) as CarouselPreset[];

/** Seconds between slides when autoplay is on and no interval is set; the backend accepts 3 to 15. */
export const DEFAULT_INTERVAL_SECONDS = 5;
export const MIN_INTERVAL_SECONDS = 3;
export const MAX_INTERVAL_SECONDS = 15;
export const MAX_SLIDES = 20;

export function presetOf(name: string | undefined): CarouselPresetSpec {
  return CAROUSEL_PRESETS[name as CarouselPreset] ?? CAROUSEL_PRESETS.CARDS;
}
