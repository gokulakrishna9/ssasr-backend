import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { describe, expect, it } from 'vitest';
import publications from '../../data/biophoton/publications';
import FeaturedResearch from '../../pages/biophoton/FeaturedResearch';
import { theme } from '../../theme/theme';

/** Content-gaps Req 6: the featured publication as evidence. */

const pub = publications.find((p) => p.id === 'chandra-2025-arabidopsis');
const headings: [keyof NonNullable<NonNullable<typeof pub>['evidence']>, string][] = [
  ['demonstrated', 'What was demonstrated?'],
  ['technology', 'What technology was developed?'],
  ['limitation', 'What limitation remains?'],
  ['nextStep', 'What comes next?'],
];

describe('Featured Research evidence', () => {
  it('shows a card for every evidence field that is present, with the data text', () => {
    render(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <FeaturedResearch />
        </MemoryRouter>
      </ThemeProvider>,
    );
    for (const [key, heading] of headings) {
      const text = pub?.evidence?.[key];
      if (text) {
        expect(screen.getByRole('heading', { name: heading })).toBeInTheDocument();
        expect(screen.getByText(text)).toBeInTheDocument();
      } else {
        expect(screen.queryByRole('heading', { name: heading })).toBeNull();
      }
    }
    expect(screen.getByText('Arabidopsis thaliana')).toBeInTheDocument();
    expect(screen.getByText('Mechanical injury')).toBeInTheDocument();
  });
});
