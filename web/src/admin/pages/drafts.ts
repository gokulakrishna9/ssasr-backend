import type { RichNode } from '../../cms/api/pages';
import type { Placement, SectionView } from '../api/types';

/** The unsaved state of one section, kept by the page editor for the preview and the unsaved-changes guard. */
export interface SectionDraft {
  heading: string;
  body: RichNode;
  visible: boolean;
  placement: Placement;
}

export function draftOf(s: SectionView): SectionDraft {
  return { heading: s.heading ?? '', body: s.body, visible: s.visible, placement: s.placement };
}

export function sameDraft(a: SectionDraft, b: SectionDraft): boolean {
  return a.heading === b.heading && a.visible === b.visible && a.placement === b.placement && JSON.stringify(a.body) === JSON.stringify(b.body);
}

/** The plain text of a document, for the "your text" copy field after a conflict. */
export function plainText(node: RichNode | undefined): string {
  if (!node) return '';
  if (node.type === 'text') return node.text ?? '';
  if (node.type === 'hardBreak') return '\n';
  const inner = (node.content ?? []).map(plainText).join('');
  return ['paragraph', 'heading', 'listItem', 'tableRow', 'blockquote'].includes(node.type) ? `${inner}\n` : node.type === 'tableCell' || node.type === 'tableHeader' ? `${inner}\t` : inner;
}

/** An empty document, as the editor writes it. */
export const EMPTY_DOC: RichNode = { type: 'doc', content: [{ type: 'paragraph' }] };