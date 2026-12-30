import { cleanup, render, screen } from '@testing-library/react';
import { ThemeProvider } from '@mui/material/styles';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it } from 'vitest';
import { theme } from '../../theme/theme';
import type { CmsPage, CmsSection } from '../api/pages';
import CmsTabSections from '../CmsTabSections';
import { raisedSurface } from './cardStyles';
import { LayoutPreviewProvider } from './LayoutPreviewContext';
import SectionGrid from './SectionGrid';
import type { Breakpoint, SectionLayout } from './types';

const para = (t: string) => ({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: t }] }] });
const section = (id: number, layout?: SectionLayout): CmsSection => ({ id, placement: 'TOP', heading: `Heading ${id}`, body: para(`Text ${id}`), layout });
const L = (xs: number, sm: number, md: number, lg: number, newRow = true, cardStyle: SectionLayout['cardStyle'] = 'PLAIN'): SectionLayout => ({ xs, sm, md, lg, newRow, cardStyle });

function grid(sections: CmsSection[], preview: Breakpoint | null = null) {
  return render(
    <ThemeProvider theme={theme}>
      <LayoutPreviewProvider value={preview}>
        <SectionGrid sections={sections} />
      </LayoutPreviewProvider>
    </ThemeProvider>,
  );
}

const cells = (c: HTMLElement) => [...c.querySelectorAll<HTMLElement>('[data-section-cell]')];

afterEach(cleanup);

describe('SectionGrid (layout spec, Requirement 9)', () => {
  it('draws sections with the default layout exactly as before: no grid, one card per row', () => {
    const { container } = grid([section(1), section(2, L(12, 12, 12, 12))]);
    expect(container.querySelector('[data-section-grid]')).toBeNull();
    expect(container.querySelectorAll('[data-content-card]')).toHaveLength(2);
    expect(screen.getByText('Text 2')).toBeInTheDocument();
  });

  it('gives each section its width at every breakpoint', () => {
    const { container } = grid([section(1, L(12, 6, 4, 3)), section(2, L(12, 6, 8, 9, false))]);
    expect(container.querySelector('[data-section-grid]')).not.toBeNull();
    const [a, b] = cells(container);
    for (const cls of ['MuiGrid-grid-xs-12', 'MuiGrid-grid-sm-6', 'MuiGrid-grid-md-4', 'MuiGrid-grid-lg-3']) expect(a.className).toContain(cls);
    for (const cls of ['MuiGrid-grid-xs-12', 'MuiGrid-grid-sm-6', 'MuiGrid-grid-md-8', 'MuiGrid-grid-lg-9']) expect(b.className).toContain(cls);
  });

  it('starts a new row before a section that asks for one, but not before the first', () => {
    const { container } = grid([section(1, L(6, 6, 6, 6)), section(2, L(6, 6, 6, 6, false)), section(3, L(6, 6, 6, 6, true)), section(4, L(6, 6, 6, 6, false))]);
    const children = [...container.querySelector('[data-section-grid]')!.children];
    const kinds = children.map((el) => (el.hasAttribute('data-row-break') ? 'break' : 'cell'));
    expect(kinds).toEqual(['cell', 'cell', 'break', 'cell', 'cell']);
    const breakBox = container.querySelector<HTMLElement>('[data-row-break]')!;
    expect(getComputedStyle(breakBox).flexBasis).toBe('100%');
    expect(getComputedStyle(breakBox).height).toBe('0px');
  });

  it('stretches every card to the height of its row', () => {
    const { container } = grid([section(1, L(6, 6, 6, 6)), section(2, L(6, 6, 6, 6, false))]);
    for (const cell of cells(container)) {
      expect(getComputedStyle(cell).display).toBe('flex');
      const card = cell.querySelector<HTMLElement>('[data-content-card]')!;
      expect(getComputedStyle(card).flexGrow).toBe('1');
    }
    expect(getComputedStyle(container.querySelector('[data-section-grid]')!).alignItems).toBe('stretch');
  });

  it('draws each card style, and a raised card stands out from the page', () => {
    const { container } = grid(['PLAIN', 'RAISED', 'OUTLINED', 'TINTED'].map((s, i) => section(i + 1, L(6, 6, 6, 6, i % 2 === 0, s as SectionLayout['cardStyle']))));
    expect(cells(container).map((c) => c.dataset.cardStyle)).toEqual(['PLAIN', 'RAISED', 'OUTLINED', 'TINTED']);
    const card = (i: number) => getComputedStyle(cells(container)[i].querySelector('[data-content-card]')!);
    expect(card(1).backgroundColor).not.toBe(card(0).backgroundColor);
    expect(card(2).borderTopStyle).toBe('solid');
    expect(card(3).boxShadow).toBe('none');
    expect(raisedSurface(theme)).not.toBe(theme.palette.background.default);
  });

  it('uses the width of the screen the admin preview shows, whatever the window size', () => {
    const { container } = grid([section(1, L(12, 6, 4, 3))], 'md');
    const [cell] = cells(container);
    expect(cell.className).toContain('MuiGrid-grid-xs-4');
    expect(cell.className).not.toContain('MuiGrid-grid-md-4');
  });
});

describe('tab bar styles (layout spec, Requirement 9.5)', () => {
  const twoTabs = (tabStyle: CmsPage['tabStyle']): CmsPage => ({
    id: 1, path: '/x', kind: 'CONTENT', title: 'X', tabStyle,
    tabs: [
      { slug: 'one', title: 'One', hasCodeContent: false, sections: [section(1)] },
      { slug: 'two', title: 'Two', hasCodeContent: false, sections: [section(2)] },
    ],
  });
  function tabs(page: CmsPage, preview: Breakpoint | null = null) {
    return render(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <LayoutPreviewProvider value={preview}>
            <CmsTabSections page={page} />
          </LayoutPreviewProvider>
        </MemoryRouter>
      </ThemeProvider>,
    );
  }

  it('draws the standard bar by default and rounded buttons for PILLS', () => {
    tabs(twoTabs(undefined));
    expect(screen.getByRole('tablist').closest('[data-tab-style]')?.getAttribute('data-tab-style')).toBe('STANDARD');
    cleanup();
    tabs(twoTabs('PILLS'));
    expect(screen.getByRole('tablist').closest('[data-tab-style]')?.getAttribute('data-tab-style')).toBe('PILLS');
  });

  it('draws SIDE as a vertical bar on wide screens and falls back to the standard bar on small ones', () => {
    tabs(twoTabs('SIDE'), 'lg');
    expect(screen.getByRole('tablist')).toHaveAttribute('aria-orientation', 'vertical');
    cleanup();
    tabs(twoTabs('SIDE'), 'xs');
    expect(screen.getByRole('tablist')).not.toHaveAttribute('aria-orientation', 'vertical');
    cleanup();
    tabs(twoTabs('SIDE')); // jsdom: the window is narrower than md
    expect(screen.getByRole('tablist').closest('[data-tab-style]')?.getAttribute('data-tab-style')).toBe('STANDARD');
  });

  it('shows the TOP and then the BOTTOM sections of the selected tab', () => {
    const page = twoTabs('STANDARD');
    page.tabs[0].sections = [{ ...section(1), placement: 'BOTTOM' }, section(3)];
    tabs(page);
    const texts = [...document.querySelectorAll('[data-content-card]')].map((c) => c.textContent);
    expect(texts[0]).toContain('Text 3');
    expect(texts[1]).toContain('Text 1');
  });
});
