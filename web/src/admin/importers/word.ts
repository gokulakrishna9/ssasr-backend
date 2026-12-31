import { generateJSON } from '@tiptap/core';
import type { RichNode } from '../../cms/api/pages';
import { extensions, isAllowedHref } from '../editor/extensions';
import { bytesOf } from './bytes';

/**
 * Word (.docx) to the editor's rich text, in the Editor's browser (layout spec, Requirements 13.7 to 13.10). The file
 * is read here and never sent to the backend. Word headings 1 and 2 become level 3, deeper ones level 4; bold, italic,
 * underline, lists, tables and links with allowed addresses are kept; the rest is dropped and listed. Images are
 * collected, not placed: the caller uploads them to the media library and lists them for the Editor to place.
 */

/** An image found in the document, not yet uploaded. */
export interface WordImage {
  contentType: string;
  bytes: ArrayBuffer;
}

/** One part of the document: before the first Word heading 1, or from one heading 1 to the next. */
export interface WordPart {
  /** The heading 1 that starts the part, as the Section heading; null for the text before the first one. */
  heading: string | null;
  doc: RichNode;
}

export interface WordImport {
  /** The whole document, headings 1 included as level 3. */
  doc: RichNode;
  /** The document cut before each Word heading 1, for one Section per part. */
  parts: WordPart[];
  dropped: string[];
  images: WordImage[];
}

export class WordImportError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'WordImportError';
  }
}

/** Word style names to the allowed elements; `word-h1` marks where a split starts. */
const STYLE_MAP = [
  // Word writes built-in style names in lower case ("heading 1") and shows them capitalised; both forms are listed.
  ...['Title', 'title'].map((n) => `p[style-name='${n}'] => h3:fresh`),
  ...['Heading 1', 'heading 1'].map((n) => `p[style-name='${n}'] => h3.word-h1:fresh`),
  ...['Heading 2', 'heading 2'].map((n) => `p[style-name='${n}'] => h3:fresh`),
  ...[3, 4, 5, 6].flatMap((level) => [`Heading ${level}`, `heading ${level}`]).map((n) => `p[style-name='${n}'] => h4:fresh`),
  'u => u',
];

const EMPTY: RichNode = { type: 'doc', content: [{ type: 'paragraph' }] };

function toDoc(html: string): RichNode {
  const json = generateJSON(html, extensions) as RichNode;
  return json.content && json.content.length > 0 ? json : EMPTY;
}

/** Plain words for the dropped list, from mammoth's messages. */
function describeMessage(message: string): string {
  const style = /^Unrecognised (paragraph|run) style: '([^']+)'/.exec(message);
  if (style) return `the Word style "${style[2]}" (its text is kept as plain ${style[1] === 'run' ? 'text' : 'paragraphs'})`;
  return message.replace(/\.$/, '');
}

export async function convertWord(input: File | ArrayBuffer): Promise<WordImport> {
  const arrayBuffer = await bytesOf(input);
  const images: WordImage[] = [];
  const { default: mammoth } = await import('mammoth');
  let result: { value: string; messages: { type: string; message: string }[] };
  try {
    result = await mammoth.convertToHtml(
      { arrayBuffer },
      {
        styleMap: STYLE_MAP,
        includeDefaultStyleMap: true,
        ignoreEmptyParagraphs: true,
        // collect each image, place none (Requirement 13.9)
        convertImage: mammoth.images.imgElement(async (image: { contentType: string; readAsArrayBuffer: () => Promise<ArrayBuffer> }) => {
          images.push({ contentType: image.contentType, bytes: await image.readAsArrayBuffer() });
          return { src: '' };
        }),
      },
    );
  } catch (cause) {
    const error = new WordImportError('The file cannot be read as a Word document (.docx). Save it as .docx and try again.');
    (error as Error & { cause?: unknown }).cause = cause;
    throw error;
  }

  // Parsed, never inserted into the page.
  const page = new DOMParser().parseFromString(`<body>${result.value}</body>`, 'text/html');
  const dropped: string[] = [];

  // footnotes and endnotes: the notes at the end and their numbers in the text
  const notes = page.querySelectorAll('li[id^="footnote-"], li[id^="endnote-"]');
  if (notes.length > 0) {
    dropped.push(`${notes.length} footnote${notes.length === 1 ? '' : 's'} or endnote${notes.length === 1 ? '' : 's'}`);
    notes.forEach((li) => {
      const list = li.parentElement;
      li.remove();
      if (list && list.children.length === 0) list.remove();
    });
    page.querySelectorAll('a[id^="footnote-ref-"], a[id^="endnote-ref-"]').forEach((a) => (a.closest('sup') ?? a).remove());
  }
  page.querySelectorAll('img').forEach((img) => img.remove());

  let refused = 0;
  page.querySelectorAll('a').forEach((a) => {
    const href = a.getAttribute('href');
    if (!href || !isAllowedHref(href)) {
      refused += 1;
      a.replaceWith(...Array.from(a.childNodes));
    }
  });
  if (refused > 0) {
    dropped.push(`${refused} link${refused === 1 ? '' : 's'} whose address is not allowed (only https, http, mailto, tel and paths on this site); the text is kept`);
  }

  const seen = new Set<string>();
  for (const m of result.messages) {
    if (m.type !== 'warning') continue;
    const text = describeMessage(m.message);
    if (!seen.has(text)) {
      seen.add(text);
      dropped.push(text);
    }
  }
  dropped.push('Fonts, colours, text boxes, comments, tracked changes and fields');

  const body = page.body;
  const doc = toDoc(body.innerHTML);

  // the parts: cut before each heading 1, which becomes the part's heading
  const parts: WordPart[] = [];
  let heading: string | null = null;
  let chunk: Element[] = [];
  const flush = () => {
    const html = chunk.map((e) => e.outerHTML).join('');
    if (heading !== null || html.trim() !== '') parts.push({ heading, doc: toDoc(html) });
  };
  for (const el of Array.from(body.children)) {
    if (el.tagName === 'H3' && el.classList.contains('word-h1')) {
      flush();
      heading = (el.textContent ?? '').trim().slice(0, 200) || null;
      chunk = [];
    } else {
      chunk.push(el);
    }
  }
  flush();

  return { doc, parts, dropped, images };
}

/** The Section's text with the imported text after it. */
export function appendDoc(existing: RichNode, imported: RichNode): RichNode {
  const isEmptyDoc = (d: RichNode) => (d.content ?? []).every((n) => n.type === 'paragraph' && !(n.content ?? []).length);
  if (isEmptyDoc(existing)) return imported;
  return { type: 'doc', content: [...(existing.content ?? []), ...(imported.content ?? [])] };
}

/** Image formats the media library takes, and its limit (Requirement 13.9). */
export const IMAGE_TYPES: Record<string, string> = { 'image/jpeg': 'jpg', 'image/png': 'png', 'image/gif': 'gif', 'image/webp': 'webp' };
export const IMAGE_MAX_BYTES = 5 * 1024 * 1024;
