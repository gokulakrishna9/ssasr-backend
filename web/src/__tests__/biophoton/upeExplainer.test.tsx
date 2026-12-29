import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { describe, expect, it } from 'vitest';
import upeExplainer from '../../data/biophoton/upeExplainer';
import TechnologyUPE from '../../pages/biophoton/TechnologyUPE';
import { theme } from '../../theme/theme';

/** Content-gaps Req 8: UPE explainer content on the UPE Technology page. */

const renderPage = () =>
  render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <TechnologyUPE />
      </MemoryRouter>
    </ThemeProvider>,
  );

const allItems = [
  ...upeExplainer.characteristics.items,
  ...upeExplainer.origin.items,
  ...upeExplainer.detection.items,
  ...upeExplainer.applications.groups.flatMap((g) => g.items),
  ...upeExplainer.limitations.items,
];

describe('UPE explainer', () => {
  it('renders every explainer item (Req 8.1)', () => {
    renderPage();
    for (const item of allItems) expect(screen.getByText(item)).toBeInTheDocument();
  });

  it('puts Limitations at the same heading level as the applications (Req 8.2)', () => {
    renderPage();
    const apps = screen.getByRole('heading', { name: upeExplainer.applications.heading });
    const limits = screen.getByRole('heading', { name: upeExplainer.limitations.heading });
    expect(limits.tagName).toBe(apps.tagName);
  });

  it('keeps the current photon figure until the owner picks one (Req 8.4)', () => {
    renderPage();
    expect(screen.getByText(/fewer than 1000 photons per second per square centimetre/)).toBeInTheDocument();
  });

  it('uses none of the reworded claim phrases (Req 8.3)', () => {
    const text = JSON.stringify(upeExplainer).toLowerCase();
    for (const phrase of ['non-invasive', 'diagnostic', 'early disease detection', 'clinical', 'wearable', 'powerful']) {
      expect(text).not.toContain(phrase);
    }
  });
});
