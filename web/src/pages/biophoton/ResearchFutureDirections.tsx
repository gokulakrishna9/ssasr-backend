import { Alert, Box, Chip, Grid, Stack, Typography } from '@mui/material';
import ContentCard from '../../components/ContentCard';
import CtaButton from '../../components/biophoton/CtaButton';
import EvidenceMaturityLabel from '../../components/biophoton/EvidenceMaturityLabel';
import CmsOr from '../../cms/CmsOr';
import PageShell from '../../components/biophoton/PageShell';
import ResponsiveTable from '../../components/biophoton/ResponsiveTable';
import { SPACING } from '../../layout';
import {
  futureDirectionsIntro,
  researchDirections,
  roadmapColumns,
  upeRoadmap,
} from '../../data/biophoton/futureDirections';

// Always shown on each card.
const fields = [
  { key: 'question', label: 'Scientific question' },
  { key: 'objective', label: 'SSASR objective' },
] as const;
// Shown when the visitor opens "Platform and partners", so the page stays within its height budget.
const moreFields = [
  { key: 'platform', label: 'Planned platform' },
  { key: 'collaborationNeeded', label: 'Collaboration needed' },
] as const;

const summarySx = {
  cursor: 'pointer',
  fontWeight: 600,
  color: 'secondary.main',
  '&:focus-visible': { outline: '2px solid', outlineColor: 'secondary.main', outlineOffset: 2 },
} as const;

/**
 * Planned research directions (content-gaps Req 7). The title bar says "Future Directions" so it
 * fits beside the Back button at 375px; the menu label is "Future Research Directions".
 */
const ResearchFutureDirections = () => (
  <PageShell
    title="Future Directions"
    subtitle={futureDirectionsIntro.subtitle}
    breadcrumbs={[{ label: 'Research', to: '/biophoton/research/research-areas' }, { label: 'Future Directions' }]}
  >
    <Stack spacing={SPACING.card.gap} useFlexGap>
      <CmsOr
        placement="TOP"
        fallback={
          <>
          <Grid container spacing={SPACING.card.gap} alignItems="stretch">
            <Grid item xs={12} xl={6}>
              <ContentCard sx={{ height: '100%' }}>
                <Stack spacing={2}>
                  {futureDirectionsIntro.paragraphs.map((p) => (
                    <Typography key={p} variant="body1">{p}</Typography>
                  ))}
                  <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap" aria-label="Research pathway">
                    {futureDirectionsIntro.pathway.map((step, i) => (
                      <Chip key={step} size="small" variant="outlined" label={`${i + 1}. ${step}`} />
                    ))}
                  </Stack>
                  <Alert severity="info">{futureDirectionsIntro.plannedNote}</Alert>
                </Stack>
              </ContentCard>
            </Grid>
            <Grid item xs={12} xl={6}>
              <ContentCard sx={{ height: '100%' }}>
                <Typography variant="h5" component="h2" gutterBottom>UPE technology roadmap</Typography>
                <ResponsiveTable
                  caption="UPE technology roadmap"
                  columns={roadmapColumns}
                  rows={upeRoadmap.map((r) => ({ current: r.current, next: r.next, longerTerm: r.longerTerm }))}
                />
              </ContentCard>
            </Grid>
          </Grid>
    
          <Box>
            <Typography variant="h5" component="h2" gutterBottom data-card-exempt="heading of a card list">
              Research directions
            </Typography>
            <Grid container spacing={SPACING.card.gap}>
              {researchDirections.map((d) => (
                <Grid item key={d.id} xs={12} lg={6} xl={3}>
                  <ContentCard sx={{ height: '100%' }}>
                    <Stack spacing={1.5}>
                      <Typography variant="h6" component="h3" color="text.secondary">{d.title}</Typography>
                      <Box><EvidenceMaturityLabel level={d.evidenceLevel} /></Box>
                      {fields.map((f) => (
                        <Box key={f.key}>
                          <Typography variant="subtitle2" component="p">{f.label}</Typography>
                          <Typography variant="body2">{d[f.key]}</Typography>
                        </Box>
                      ))}
                      <Box component="details">
                        <Typography component="summary" variant="body2" sx={summarySx}>Platform and partners</Typography>
                        <Stack spacing={1.5} sx={{ mt: 1.5 }}>
                          {moreFields.map((f) => (
                            <Box key={f.key}>
                              <Typography variant="subtitle2" component="p">{f.label}</Typography>
                              <Typography variant="body2">{d[f.key]}</Typography>
                            </Box>
                          ))}
                        </Stack>
                      </Box>
                    </Stack>
                  </ContentCard>
                </Grid>
              ))}
            </Grid>
          </Box>
          </>
        }
      />
      <Stack direction="row" spacing={2} useFlexGap flexWrap="wrap">
        <CtaButton label="Collaborate with SSASR" to="/biophoton/collaborate/academic" />
        <CtaButton label="Ways to support research" to="/biophoton/fund-research/funding-opportunities" variant="outlined" />
      </Stack>
    </Stack>
  </PageShell>
);

export default ResearchFutureDirections;
