/**
 * Section layout and tab bar style (spec ssasr-single-image-and-layout, Requirements 8 and 9). The backend sends a
 * section's `layout` only when it differs from the default, and `tabStyle` with every page.
 */
export type CardStyle = 'PLAIN' | 'RAISED' | 'OUTLINED' | 'TINTED';
export type TabStyle = 'STANDARD' | 'PILLS' | 'SIDE';
export type Breakpoint = 'xs' | 'sm' | 'md' | 'lg';

export const BREAKPOINTS: readonly Breakpoint[] = ['xs', 'sm', 'md', 'lg'];
export const CARD_STYLES: readonly CardStyle[] = ['PLAIN', 'RAISED', 'OUTLINED', 'TINTED'];
export const TAB_STYLES: readonly TabStyle[] = ['STANDARD', 'PILLS', 'SIDE'];

export interface SectionLayout {
  xs: number;
  sm: number;
  md: number;
  lg: number;
  newRow: boolean;
  cardStyle: CardStyle;
}

/** Today's look: full width at every size, its own row, the usual card. */
export const DEFAULT_LAYOUT: SectionLayout = { xs: 12, sm: 12, md: 12, lg: 12, newRow: true, cardStyle: 'PLAIN' };

export function layoutOf(section: { layout?: SectionLayout | null }): SectionLayout {
  return section.layout ?? DEFAULT_LAYOUT;
}

export function isDefaultLayout(layout: SectionLayout | null | undefined): boolean {
  if (!layout) return true;
  return layout.xs === 12 && layout.sm === 12 && layout.md === 12 && layout.lg === 12 && layout.newRow && layout.cardStyle === 'PLAIN';
}
