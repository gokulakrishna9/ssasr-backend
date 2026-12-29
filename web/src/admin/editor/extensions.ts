import Image from '@tiptap/extension-image';
import Link from '@tiptap/extension-link';
import { Table, TableCell, TableHeader, TableRow } from '@tiptap/extension-table';
import { ReactNodeViewRenderer } from '@tiptap/react';
import StarterKit from '@tiptap/starter-kit';
import { LinkBubbleMenuHandler } from 'mui-tiptap';
import MediaImageView from './MediaImageView';

/** Link addresses the backend accepts (backend design, "Rich-text validation"): http(s), mailto, tel, or a path from `/`. */
export function isAllowedHref(url: string): boolean {
  if (/[\s\\\u0000-\u001f]/.test(url) || url.length > 2000) return false;
  return /^(https?:\/\/[^/\s]|mailto:.|tel:.|\/(?!\/))/i.test(url);
}

/**
 * The image node: one attribute, `mediaId`. The picture is shown by a node view from the media library; a pasted
 * image with a free address is not accepted, because `parseHTML` reads only images that carry a media id.
 */
export const MediaImage = Image.extend({
  name: 'image',
  addAttributes() {
    return {
      mediaId: {
        default: null,
        parseHTML: (el: HTMLElement) => {
          const n = Number(el.getAttribute('data-media-id'));
          return Number.isInteger(n) && n > 0 ? n : null;
        },
      },
    };
  },
  parseHTML() {
    return [{ tag: 'img[data-media-id]' }];
  },
  renderHTML({ HTMLAttributes }) {
    return ['img', { 'data-media-id': String(HTMLAttributes.mediaId), alt: '' }];
  },
  addNodeView() {
    return ReactNodeViewRenderer(MediaImageView);
  },
}).configure({ inline: true });

/**
 * Exactly the nodes and marks of the backend allow-list (Requirement 9.5): paragraphs, headings 3 and 4, bold,
 * italic, underline, link, bullet and ordered lists, quote, rule, hard break, table, image. No code, code block or
 * strike. The link mark keeps only `href` and `title`.
 */
export const extensions = [
  StarterKit.configure({
    heading: { levels: [3, 4] },
    codeBlock: false,
    code: false,
    strike: false,
    link: false,
  }),
  Link.extend({
    addAttributes() {
      return { href: { default: null }, title: { default: null } };
    },
  }).configure({
    openOnClick: false,
    autolink: false,
    protocols: ['http', 'https', 'mailto', 'tel'],
    isAllowedUri: (url) => isAllowedHref(url),
  }),
  LinkBubbleMenuHandler,
  Table.configure({ resizable: false }),
  TableRow,
  TableHeader,
  TableCell,
  MediaImage,
];