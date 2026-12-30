import type { RichNode } from '../../cms/api/pages';
import type { Placement, SectionView } from '../api/types';
import { DEFAULT_LAYOUT } from '../../cms/layout/types';
import type { SectionLayout } from '../../cms/layout/types';

/** The unsaved state of one section, kept by the page editor for the preview and the unsaved-changes guard. */
export interface SectionDraft {
  heading: string;
  /** The text of a text section (an empty document for a component section, where it is not used). */
  body: RichNode;
  /** The type and configuration of a component section (layout spec, Requirement 11); missing for text. */
  component?: { type: string; config: unknown };
  visible: boolean;
  placement: Placement;
  layout: SectionLayout;
}

/** An empty document, as the editor writes it. */
export const EMPTY_DOC: RichNode = { type: 'doc', content: [{ type: 'paragraph' }] };

export function draftOf(s: SectionView): SectionDraft {
  return {
    heading: s.heading ?? '',
    body: s.body ?? EMPTY_DOC,
    ...(s.kind === 'COMPONENT' && s.component ? { component: { type: s.component.type, config: s.component.config } } : {}),
    visible: s.visible,
    placement: s.placement,
    layout: s.layout ?? DEFAULT_LAYOUT,
  };
}

export function sameDraft(a: SectionDraft, b: SectionDraft): boolean {
  return (
    a.heading === b.heading &&
    a.visible === b.visible &&
    a.placement === b.placement &&
    sameLayout(a.layout, b.layout) &&
    JSON.stringify(a.body) === JSON.stringify(b.body) &&
    JSON.stringify(a.component ?? null) === JSON.stringify(b.component ?? null)
  );
}

export function sameLayout(a: SectionLayout, b: SectionLayout): boolean {
  return a.xs === b.xs && a.sm === b.sm && a.md === b.md && a.lg === b.lg && a.newRow === b.newRow && a.cardStyle === b.cardStyle;
}

/** The plain text of a document, for the "your text" copy field after a conflict. */
export function plainText(node: RichNode | undefined): string {
  if (!node) return '';
  if (node.type === 'text') return node.text ?? '';
  if (node.type === 'hardBreak') return '\n';
  const inner = (node.content ?? []).map(plainText).join('');
  return ['paragraph', 'heading', 'listItem', 'tableRow', 'blockquote'].includes(node.type) ? `${inner}\n` : node.type === 'tableCell' || node.type === 'tableHeader' ? `${inner}\t` : inner;
}
