import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { describe, expect, it } from 'vitest';
import { futureDirectionsIntro, researchDirections, upeRoadmap } from '../../data/biophoton/futureDirections';
import ResearchFutureDirections from '../../pages/biophoton/ResearchFutureDirections';
import { theme } from '../../theme/theme';

/** Content-gaps Req 7: Future Research Directions page. */

const renderPage = () =>
  render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <ResearchFutureDirections />
      </MemoryRouter>
    </ThemeProvider>,
  );

describe('Future Research Directions', () => {
  it('lists the seven directions, each with an early evidence level (Req 7.2, 7.4)', () => {
    expect(researchDirections).toHaveLength(7);
    renderPage();
    for (const d of researchDirections) {
      const heading = screen.getByRole('heading', { level: 3, name: d.title });
      const card = heading.closest('.MuiCard-root, .MuiPaper-root') as HTMLElement;
      expect(within(card).getByText(new RegExp(`^Maturity: ${d.evidenceLevel}/8`))).toBeInTheDocument();
      for (const text of [d.question, d.objective]) {
        expect(within(card).getByText(text)).toBeVisible();
      }
      // Platform and collaboration sit in a closed <details> that the visitor can open.
      const details = within(card).getByText('Platform and partners').closest('details') as HTMLDetailsElement;
      expect(details.open).toBe(false);
      for (const text of [d.platform, d.collaborationNeeded]) {
        expect(within(details).getByText(text)).toBeInTheDocument();
      }
      expect(d.evidenceLevel).toBeLessThanOrEqual(2);
    }
  });

  it('states that these are planned directions, not current capabilities (Req 7.4)', () => {
    renderPage();
    expect(screen.getByText(futureDirectionsIntro.plannedNote)).toBeInTheDocument();
  });

  it('shows the roadmap as a labelled, keyboard-scrollable table (Req 7.3, 15.3)', () => {
    renderPage();
    const region = screen.getByRole('region', { name: 'UPE technology roadmap' });
    expect(region).toHaveAttribute('tabindex', '0');
    const table = within(region).getByRole('table');
    expect(within(table).getAllByRole('columnheader').map((c) => c.textContent)).toEqual([
      'Current capability',
      'Next development',
      'Longer-term opportunity',
    ]);
    expect(within(table).getAllByRole('row')).toHaveLength(upeRoadmap.length + 1);
  });

  it('ends with links to Collaborate and to supporting research (Req 7.6)', () => {
    renderPage();
    expect(screen.getByRole('button', { name: 'Collaborate with SSASR' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Ways to support research' })).toBeInTheDocument();
  });

  it('uses no investment wording (Req 7.5, 2.5)', () => {
    const { container } = renderPage();
    expect(container.textContent ?? '').not.toMatch(/\binvest(or|ment|ing)?\b/i);
  });
});
