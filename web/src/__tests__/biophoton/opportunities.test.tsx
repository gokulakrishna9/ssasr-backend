import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { describe, expect, it } from 'vitest';
import QuestionAnswerList from '../../components/biophoton/QuestionAnswerList';
import { opportunityDisclaimer, opportunityMap, technologyAnswers } from '../../data/biophoton/opportunities';
import TranslationIndustryOpportunities from '../../pages/biophoton/TranslationIndustryOpportunities';
import { theme } from '../../theme/theme';

/** Content-gaps Req 10: translation opportunity map, disclaimer and Technology Q&A. */

const wrap = (ui: React.ReactNode) =>
  render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>{ui}</MemoryRouter>
    </ThemeProvider>,
  );

describe('translation opportunity map', () => {
  it('shows the eight rows in a labelled table, followed by the disclaimer (Req 10.1, 10.2)', () => {
    expect(opportunityMap).toHaveLength(8);
    wrap(<TranslationIndustryOpportunities />);
    const region = screen.getByRole('region', { name: 'Translation opportunity map' });
    const rows = within(region).getAllByRole('row').slice(1);
    expect(rows.map((r) => within(r).getAllByRole('cell').map((c) => c.textContent))).toEqual(
      opportunityMap.map((o) => [o.capability, o.opportunity]),
    );
    const disclaimer = screen.getByText(opportunityDisclaimer);
    // The disclaimer comes after the table in reading order.
    expect(region.compareDocumentPosition(disclaimer) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });
});

describe('Technology Q&A (Req 10.3)', () => {
  it('has no answers until content is approved', () => {
    expect(Object.keys(technologyAnswers)).toEqual([]);
  });

  it('renders nothing when no question has an answer', () => {
    const { container } = wrap(<QuestionAnswerList heading="About" items={[{ question: 'Q?' }, { question: 'R?', answer: '  ' }]} />);
    expect(container).toBeEmptyDOMElement();
  });

  it('renders only the answered questions', () => {
    wrap(<QuestionAnswerList heading="About" items={[{ question: 'Q?', answer: 'A.' }, { question: 'R?' }]} />);
    expect(screen.getByRole('heading', { name: 'Q?' })).toBeInTheDocument();
    expect(screen.getByText('A.')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'R?' })).toBeNull();
  });
});
