import type { ChromeHeight, ChromeItem, ChromePart, ChromeTextStyle, SiteChrome } from '../../cms/api/siteChrome';

/**
 * The header and footer as the backend stores them (layout spec, Requirements 15.2, 15.3, 15.5): media by id, and a
 * `visible` flag on the Logo, the Title and each Extra_Item.
 */
export interface StoredLogo {
  image: number;
  height: ChromeHeight;
  visible: boolean;
}

export interface StoredTitle {
  text: string;
  visible: boolean;
}

export type StoredItem =
  | { kind: 'TEXT'; id: string; visible: boolean; text: string; style: ChromeTextStyle; link?: string }
  | { kind: 'IMAGE'; id: string; visible: boolean; image: number; height: ChromeHeight; link?: string };

export interface StoredPart {
  logo?: StoredLogo;
  title?: StoredTitle;
  extras: StoredItem[];
}

export interface ChromeContent {
  header: StoredPart;
  footer: StoredPart;
}

export type PartName = keyof ChromeContent;

export interface ChromeClaimWarning {
  term: string;
  /** The path of the text, for example `footer.extras[2].text`. */
  field: string;
}

/** `GET /api/v1/admin/site-chrome` and the answers of save and publish. */
export interface SiteChromeDraft {
  version: number;
  content: ChromeContent;
  /** The draft differs from what visitors see. */
  changed: boolean;
  updatedAt: string | null;
  publishedAt: string | null;
  /** `header/<id>` or `footer/<id>`: published items, which only an admin may delete. */
  publishedItemIds: string[];
  warnings: ChromeClaimWarning[];
}

/** The footer takes 6, so its row fits one line on desktop (owner, D-1). */
export const MAX_EXTRAS: Record<PartName, number> = { header: 4, footer: 6 };
export const MAX_TEXT = 120;
export const PART_LABELS: Record<PartName, string> = { header: 'Header', footer: 'Footer' };
export const HEIGHT_LABELS: Record<ChromeHeight, string> = { SMALL: 'Small', MEDIUM: 'Medium', LARGE: 'Large' };
export const STYLE_LABELS: Record<ChromeTextStyle, string> = { TITLE: 'Title', SUBTITLE: 'Subtitle', SMALL: 'Small print' };

/** A short id for a new item: letters and digits, unique enough within a part of at most 12 items. */
export function newItemId(): string {
  return `i${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
}

/**
 * What the backend will store: texts trimmed, and an empty Title or link left out.
 */
export function forSave(content: ChromeContent): ChromeContent {
  const part = (p: StoredPart): StoredPart => {
    const out: StoredPart = { extras: p.extras.map((item) => {
      const link = item.link?.trim();
      const { link: _ignored, ...rest } = item;
      const cleaned = rest.kind === 'TEXT' ? { ...rest, text: rest.text.trim() } : rest;
      return (link ? { ...cleaned, link } : cleaned) as StoredItem;
    }) };
    if (p.logo) out.logo = p.logo;
    const title = p.title?.text.trim();
    if (p.title && title) out.title = { text: title, visible: p.title.visible };
    return out;
  };
  return { header: part(content.header), footer: part(content.footer) };
}

const previewImage = (id: number) => ({ id, kind: 'IMAGE', src: `/api/v1/media/${id}` });

/** The draft as the website would show it, for the preview: hidden parts and items without an image left out. */
export function toPreview(content: ChromeContent): SiteChrome {
  const part = (p: StoredPart): ChromePart => {
    const out: ChromePart = { extras: [] };
    if (p.logo?.visible) out.logo = { image: previewImage(p.logo.image), height: p.logo.height };
    const title = p.title?.text.trim();
    if (p.title?.visible && title) out.title = { text: title };
    out.extras = p.extras.flatMap((item): ChromeItem[] => {
      if (!item.visible) return [];
      const link = item.link?.trim() || undefined;
      if (item.kind === 'TEXT') return item.text.trim() ? [{ kind: 'TEXT', id: item.id, text: item.text.trim(), style: item.style, link }] : [];
      return [{ kind: 'IMAGE', id: item.id, image: previewImage(item.image), height: item.height, link }];
    });
    return out;
  };
  return { header: part(content.header), footer: part(content.footer) };
}

/** "Header, item 2, text" for the field `content.header.extras[1].text` of an error answer. */
export function fieldLabel(path: string): string {
  const m = /^(?:content\.)?(header|footer)(.*)$/.exec(path);
  if (!m) return path === 'acknowledgeClaims' ? 'Claim terms' : path;
  const rest = m[2]
    .replace(/\.extras\[(\d+)\]/, (_, n: string) => `, item ${Number(n) + 1}`)
    .replace(/\.extras$/, ', items')
    .replace(/\./g, ', ');
  return PART_LABELS[m[1] as PartName] + rest;
}