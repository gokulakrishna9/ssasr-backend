import fc from 'fast-check';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { describe, expect, it } from 'vitest';
import ResearcherDirectory, { filterResearchers } from '../../components/biophoton/ResearcherDirectory';
import type { DirectoryPerson } from '../../components/biophoton/ResearcherDirectory';
import {
  directoryText,
  expertiseAreaLabels,
  peopleGroups,
  researcherPath,
  roleFilters,
} from '../../data/biophoton/researcherDirectory';
import researchers from '../../data/biophoton/researchers';
import { theme } from '../../theme/theme';

/** Content-gaps Req 5.4: client-side search and filters over the researchers. */

const expertiseIds = Object.keys(expertiseAreaLabels);
const roleIds = roleFilters.map((r) => r.id);
const categories = peopleGroups.map((g) => g.category);

const personArb: fc.Arbitrary<DirectoryPerson> = fc.record({
  id: fc.uuid(),
  name: fc.string({ minLength: 1, maxLength: 20 }),
  role: fc.string({ maxLength: 20 }),
  affiliation: fc.string({ maxLength: 10 }),
  category: fc.constantFrom(...categories),
  researchInterests: fc.array(fc.string({ maxLength: 12 }), { maxLength: 4 }),
  expertiseAreas: fc.subarray(expertiseIds),
});

const filtersArb = fc.record({
  query: fc.oneof(fc.constant(''), fc.string({ maxLength: 8 }), fc.constantFrom('upe', 'plant', 'Biophotonics')),
  expertise: fc.option(fc.constantFrom(...expertiseIds), { nil: null }),
  role: fc.option(fc.constantFrom(...roleIds), { nil: null }),
});

const run = (people: DirectoryPerson[], f: Parameters<typeof filterResearchers>[1]) =>
  filterResearchers(people, f, roleFilters, expertiseAreaLabels);

describe('filterResearchers', () => {
  it('returns a subset, in the original order', () => {
    fc.assert(
      fc.property(fc.array(personArb, { maxLength: 15 }), filtersArb, (people, f) => {
        const result = run(people, f);
        const indexes = result.map((p) => people.indexOf(p));
        expect(indexes.every((i) => i >= 0)).toBe(true);
        expect([...indexes].sort((a, b) => a - b)).toEqual(indexes);
      }),
    );
  });

  it('every result matches the expertise and role filters and every query word', () => {
    fc.assert(
      fc.property(fc.array(personArb, { maxLength: 15 }), filtersArb, (people, f) => {
        for (const p of run(people, f)) {
          if (f.expertise) expect(p.expertiseAreas).toContain(f.expertise);
          if (f.role) expect(roleFilters.find((r) => r.id === f.role)?.categories).toContain(p.category);
          const text = [p.name, p.role, ...(p.researchInterests ?? []), ...(p.expertiseAreas ?? []).map((a) => expertiseAreaLabels[a as keyof typeof expertiseAreaLabels])]
            .join(' ')
            .toLowerCase();
          for (const w of f.query.toLowerCase().split(/\s+/).filter(Boolean)) expect(text).toContain(w);
        }
      }),
    );
  });

  it('with no query and no filters returns everyone', () => {
    fc.assert(
      fc.property(fc.array(personArb, { maxLength: 15 }), (people) => {
        expect(run(people, { query: '', expertise: null, role: null })).toEqual(people);
      }),
    );
  });

  it('finds the real UPE researchers by an expertise label', () => {
    const names = run(researchers, { query: 'biophotonics / upe', expertise: null, role: null }).map((r) => r.id);
    expect(names).toEqual(expect.arrayContaining(['hr-naidu', 'anil-chandra']));
  });
});

describe('ResearcherDirectory', () => {
  const renderDirectory = () =>
    render(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <ResearcherDirectory
            people={researchers}
            groups={peopleGroups}
            expertiseOptions={Object.entries(expertiseAreaLabels).map(([id, label]) => ({ id, label }))}
            roles={roleFilters}
            text={directoryText}
            profilePath={researcherPath}
          />
        </MemoryRouter>
      </ThemeProvider>,
    );

  it('shows everyone at first, grouped, with profile links', () => {
    renderDirectory();
    expect(screen.getByText(directoryText.resultCount(researchers.length))).toBeInTheDocument();
    for (const r of researchers) {
      expect(screen.getByRole('link', { name: r.name })).toHaveAttribute('href', researcherPath(r.id));
    }
    // Nobody is called an SSASR member (Req 5.6).
    expect(screen.queryByText(/ssasr members?\b/i)).toBeNull();
  });

  it('announces the result count and narrows the list as the visitor types', async () => {
    renderDirectory();
    const search = screen.getByRole('searchbox', { name: directoryText.searchLabel });
    await userEvent.type(search, 'epigenetics');
    const count = screen.getByText(directoryText.resultCount(1));
    expect(count).toHaveAttribute('aria-live', 'polite');
    expect(search).toHaveAttribute('aria-describedby', count.id);
    expect(screen.getByRole('link', { name: 'Dr. Ramya Raghavan' })).toBeInTheDocument();
  });

  it('filters by role with the keyboard', async () => {
    renderDirectory();
    const group = screen.getByRole('group', { name: directoryText.roleLabel });
    const scholar = within(group).getByRole('button', { name: 'Research Scholar' });
    scholar.focus();
    await userEvent.keyboard('{Enter}');
    const scholars = researchers.filter((r) => r.category === 'research-scholar');
    expect(screen.getByText(directoryText.resultCount(scholars.length))).toBeInTheDocument();
  });

  it('shows a message when nothing matches', async () => {
    renderDirectory();
    await userEvent.type(screen.getByRole('searchbox'), 'zzzz-no-match');
    expect(screen.getByText(directoryText.noResults)).toBeInTheDocument();
  });
});
