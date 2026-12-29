import { Alert, Box, Grid, Stack, Typography } from '@mui/material';
import CmsOr from '../../cms/CmsOr';
import PageShell from '../../components/biophoton/PageShell';
import CtaButton from '../../components/biophoton/CtaButton';
import EvidenceMaturityLabel from '../../components/biophoton/EvidenceMaturityLabel';
import ContentCard from '../../components/ContentCard';
import ResponsiveTable from '../../components/biophoton/ResponsiveTable';
import { SPACING } from '../../layout';
import { opportunityColumns, opportunityDisclaimer, opportunityMap } from '../../data/biophoton/opportunities';
const areas = [
  'Detector and optics development',
  'Imaging hardware and instrument engineering',
  'Signal analysis and AI software',
  'Independent testing of prototypes',
  'Agricultural and technology research partnerships',
];
const TranslationIndustryOpportunities = () => (
  <PageShell
    title="Industry Opportunities"
    subtitle="Where partners could contribute"
    breadcrumbs={[{ label: 'Translation', to: '/biophoton/translation/technology-pipeline' }, { label: 'Industry Opportunities' }]}
  >
    {/* useFlexGap: without it Stack resets the Grid's negative margin and the page scrolls sideways at 375px. */}
    <Stack spacing={3} useFlexGap>
      <CmsOr placement="TOP" fallback={<Box><EvidenceMaturityLabel level={1} /></Box>} />
      {/* Side by side from lg so the page stays within the Compact height budget. */}
      <Grid container spacing={SPACING.card.gap} alignItems="stretch">
        <Grid item xs={12} lg={6}>
          <ContentCard sx={{ height: '100%' }}>
            {/* useFlexGap: without it Stack resets the Grid's negative margin and the page scrolls sideways at 375px. */}
    <Stack spacing={3} useFlexGap>
              <Alert severity="info">
                SSASR makes no commercial claims. These are areas where partners could contribute to research and development.
              </Alert>
              <Box component="ul" sx={{ pl: 3, m: 0 }}>
                {areas.map((a) => (
                  <Typography component="li" variant="body1" key={a} sx={{ mb: 0.5 }}>{a}</Typography>
                ))}
              </Box>
              <Box><CtaButton to="/biophoton/contact/research-collaboration" label="Get in Touch" /></Box>
            </Stack>
          </ContentCard>
        </Grid>
        <Grid item xs={12} lg={6}>
          <CmsOr
            placement="BOTTOM"
            fallback={
              <ContentCard sx={{ height: '100%' }}>
                <Typography variant="h5" component="h2" gutterBottom>Translation opportunity map</Typography>
                <ResponsiveTable
                  caption="Translation opportunity map"
                  columns={opportunityColumns}
                  rows={opportunityMap.map((r) => ({ capability: r.capability, opportunity: r.opportunity }))}
                  minWidth={420}
                />
                <Alert severity="warning" sx={{ mt: 2 }}>{opportunityDisclaimer}</Alert>
              </ContentCard>
            }
          />
        </Grid>
      </Grid>
    </Stack>
  </PageShell>
);
export default TranslationIndustryOpportunities;
