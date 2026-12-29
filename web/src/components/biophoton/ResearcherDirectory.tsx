import { useId, useMemo, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Grid from '@mui/material/Grid';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Typography from '@mui/material/Typography';
import ContentCard from '../ContentCard';
import ResearcherCard from './ResearcherCard';
import { SPACING } from '../../layout';
import type { WithSx } from '../../layout/types';

/** The researcher fields the directory reads. Structural, so components stay independent of src/data. */
export interface DirectoryPerson {
  id: string;
  name: string;
  role: string;
  affiliation: string;
  category: string;
  bio?: string;
  photo?: string;
  email?: string;
  orcid?: string;
  verificationNote?: string;
  researchInterests?: string[];
  expertiseAreas?: string[];
}

export interface DirectoryOption {
  id: string;
  label: string;
}

export interface DirectoryRole extends DirectoryOption {
  categories: string[];
}

export interface DirectoryFilters {
  query: string;
  /** Expertise area id, or null for all. */
  expertise: string | null;
  /** Role filter id, or null for all. */
  role: string | null;
}

/**
 * Pure filter used by the directory (content-gaps Req 5.4). The query matches, case-insensitively,
 * the name, role, research interests and expertise labels; every word of the query must match.
 */
export function filterResearchers<T extends DirectoryPerson>(
  people: T[],
  filters: DirectoryFilters,
  roles: DirectoryRole[],
  expertiseLabels: Record<string, string>,
): T[] {
  const words = filters.query.toLowerCase().split(/\s+/).filter(Boolean);
  const role = roles.find((r) => r.id === filters.role);
  return people.filter((p) => {
    if (filters.expertise && !(p.expertiseAreas ?? []).includes(filters.expertise)) return false;
    if (role && !role.categories.includes(p.category)) return false;
    if (words.length === 0) return true;
    const haystack = [
      p.name,
      p.role,
      ...(p.researchInterests ?? []),
      ...(p.expertiseAreas ?? []).map((a) => expertiseLabels[a] ?? a),
    ]
      .join(' ')
      .toLowerCase();
    return words.every((w) => haystack.includes(w));
  });
}

export interface ResearcherDirectoryProps extends WithSx {
  people: DirectoryPerson[];
  groups: { category: string; heading: string }[];
  expertiseOptions: DirectoryOption[];
  roles: DirectoryRole[];
  text: {
    searchLabel: string;
    expertiseLabel: string;
    roleLabel: string;
    allLabel: string;
    resultCount: (n: number) => string;
    noResults: string;
  };
  /** Profile path for a person id. */
  profilePath: (id: string) => string;
}

/** Searchable, filterable list of researchers, shown in their groups (content-gaps Req 5.4, 5.6). */
export default function ResearcherDirectory({
  people,
  groups,
  expertiseOptions,
  roles,
  text,
  profilePath,
  sx,
}: ResearcherDirectoryProps) {
  const [filters, setFilters] = useState<DirectoryFilters>({ query: '', expertise: null, role: null });
  const countId = useId();
  const expertiseLabels = useMemo(
    () => Object.fromEntries(expertiseOptions.map((o) => [o.id, o.label])),
    [expertiseOptions],
  );
  const shown = filterResearchers(people, filters, roles, expertiseLabels);

  const optionGroup = (
    label: string,
    value: string | null,
    options: DirectoryOption[],
    onChange: (v: string | null) => void,
  ) => (
    <Box>
      <Typography variant="subtitle2" component="p" sx={{ mb: 0.5 }}>{label}</Typography>
      <ToggleButtonGroup
        size="small"
        exclusive
        value={value ?? ''}
        onChange={(_e, v: string | null) => onChange(v ? v : null)}
        aria-label={label}
        sx={{ flexWrap: 'wrap' }}
      >
        <ToggleButton value="">{text.allLabel}</ToggleButton>
        {options.map((o) => (
          <ToggleButton key={o.id} value={o.id}>{o.label}</ToggleButton>
        ))}
      </ToggleButtonGroup>
    </Box>
  );

  return (
    <Box sx={sx}>
      <ContentCard>
        <Stack spacing={2}>
          <TextField
            label={text.searchLabel}
            type="search"
            value={filters.query}
            onChange={(e) => setFilters((f) => ({ ...f, query: e.target.value }))}
            fullWidth
            inputProps={{ 'aria-describedby': countId }}
          />
          {optionGroup(text.expertiseLabel, filters.expertise, expertiseOptions, (v) =>
            setFilters((f) => ({ ...f, expertise: v })),
          )}
          {optionGroup(text.roleLabel, filters.role, roles, (v) => setFilters((f) => ({ ...f, role: v })))}
          <Typography id={countId} variant="body2" color="text.secondary" aria-live="polite">
            {text.resultCount(shown.length)}
          </Typography>
        </Stack>
      </ContentCard>
      {shown.length === 0 && <Alert severity="info" sx={{ mt: 3 }}>{text.noResults}</Alert>}
      {groups.map((group) => {
        const members = shown.filter((p) => p.category === group.category);
        if (members.length === 0) return null;
        return (
          <Box key={group.category} component="section" sx={{ mt: 4 }}>
            <Typography variant="h5" component="h2" gutterBottom data-card-exempt="heading of a card list">
              {group.heading}
            </Typography>
            <Grid container spacing={SPACING.card.gap}>
              {members.map((p) => (
                <Grid item key={p.id} xs={12} md={6} xl={4}>
                  <ResearcherCard
                    name={p.name}
                    role={p.role}
                    affiliation={p.affiliation}
                    photo={p.photo}
                    orcid={p.orcid}
                    email={p.email}
                    verificationNote={p.verificationNote}
                    to={profilePath(p.id)}
                  />
                </Grid>
              ))}
            </Grid>
          </Box>
        );
      })}
    </Box>
  );
}
