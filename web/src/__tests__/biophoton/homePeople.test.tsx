import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { describe, expect, it, vi } from 'vitest';
import { directoryText, researcherPath } from '../../data/biophoton/researcherDirectory';
import researchers from '../../data/biophoton/researchers';
import { theme } from '../../theme/theme';

/** Content-gaps Req 5.5, 5.8: "The People Behind the Research" on the BioPhoton home page. */

const flag = vi.hoisted(() => ({ on: false }));
vi.mock('../../data/biophoton/homeContent', async (importOriginal) => {
  const actual = (await importOriginal()) as { default: Record<string, unknown> };
  return {
    default: new Proxy(actual.default, {
      get: (target, key) => (key === 'showPeopleSection' ? flag.on : target[key as string]),
    }),
  };
});

const { default: BiophotonHomePage } = await import('../../pages/biophoton/BiophotonHomePage');

const renderHome = () =>
  render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <BiophotonHomePage />
      </MemoryRouter>
    </ThemeProvider>,
  );

describe('home page People section', () => {
  it('is off by default (owner decision Q10: keep the default)', () => {
    flag.on = false;
    renderHome();
    expect(screen.queryByText(directoryText.homeHeading)).toBeNull();
  });

  it('when switched on, shows at most 6 linked people and the directory link, with no counts', () => {
    flag.on = true;
    renderHome();
    const section = screen.getByRole('region', { name: directoryText.homeHeading });
    expect(within(section).getByRole('heading', { name: directoryText.homeHeading })).toBeInTheDocument();
    const expected = researchers.filter((r) => r.showOnHome).slice(0, 6);
    expect(expected.length).toBeGreaterThan(0);
    expect(expected.length).toBeLessThanOrEqual(6);
    for (const r of expected) {
      expect(within(section).getByRole('link', { name: r.name })).toHaveAttribute('href', researcherPath(r.id));
    }
    // CtaButton is a button that navigates on click.
    expect(within(section).getByRole('button', { name: directoryText.homeLinkLabel })).toBeInTheDocument();
    expect(within(section).queryByText(/\b\d+\s+(scientists|researchers|scholars)\b/i)).toBeNull();
  });
});
