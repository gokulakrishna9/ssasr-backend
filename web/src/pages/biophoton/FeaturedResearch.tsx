import { Box, Grid, Paper, Stack, Typography } from '@mui/material';
import { useCmsPage } from '../../cms/CmsContext';
import CmsSections from '../../cms/CmsSections';
import PageShell from '../../components/biophoton/PageShell';
import ContentCard from '../../components/ContentCard';
import { SPACING } from '../../layout';
import PublicationCard from '../../components/biophoton/PublicationCard';
import publications from '../../data/biophoton/publications';

const pub = publications.find((p) => p.id === 'chandra-2025-arabidopsis');

// Content-gaps Req 6.2: one card per evidence field that is present, in this order.
const evidenceHeadings = [
  { key: 'demonstrated', heading: 'What was demonstrated?' },
  { key: 'technology', heading: 'What technology was developed?' },
  { key: 'limitation', heading: 'What limitation remains?' },
  { key: 'nextStep', heading: 'What comes next?' },
] as const;
const notes = evidenceHeadings
  .map(({ key, heading }): { heading: string; text?: string } => ({ heading, text: pub?.evidence?.[key] }))
  .filter((n): n is { heading: string; text: string } => Boolean(n.text));
const facts = [
  { label: 'Model', value: pub?.evidence?.model },
  { label: 'Stress', value: pub?.evidence?.stress },
].filter((f): f is { label: string; value: string } => Boolean(f.value));

const FeaturedResearch = () => {
  const cms = useCmsPage();
  if (!pub) return <PageShell title="Featured Research" subtitle="Publication not available" />;
  const showAbstractImage = pub.graphicalAbstract?.copyrightCleared;
  const showLeaf = pub.leafUpeImage?.copyrightCleared === true;
  return (
    <PageShell title="Featured Research" subtitle="2025 study of ultra-weak photon emission in Arabidopsis">
      {cms ? (
        <Stack spacing={3} useFlexGap>
          <PublicationCard
            type={pub.type}
            title={pub.title}
            authors={pub.authors}
            year={pub.year}
            journal={pub.journal}
            doi={pub.doi}
            abstract={pub.abstract}
          />
          {/* the facts, the images and the four notes are the page's Sections */}
          <CmsSections placement="BOTTOM" />
        </Stack>
      ) : (
        <Stack spacing={3} useFlexGap>
          <Grid container spacing={3} alignItems="flex-start">
            <Grid item xs={12} md={6}>
          <PublicationCard
            type={pub.type}
            title={pub.title}
            authors={pub.authors}
            year={pub.year}
            journal={pub.journal}
            doi={pub.doi}
            abstract={pub.abstract}
          />
          {facts.length > 0 && (
            <ContentCard sx={{ mt: 2 }}>
              {facts.map((f) => (
                <Typography key={f.label} variant="body2">
                  <strong>{f.label}:</strong> {f.label === 'Model' ? <em>{f.value}</em> : f.value}
                </Typography>
              ))}
            </ContentCard>
          )}
            </Grid>
            <Grid item xs={12} md={6}>
              {(showAbstractImage || showLeaf) && (
                <ContentCard>
                  <Stack spacing={3}>
          {showAbstractImage && (
            <Box component="img" src={pub.graphicalAbstract?.src} alt={pub.graphicalAbstract?.alt} sx={{ maxWidth: '100%', height: 'auto', borderRadius: 1 }} />
          )}
          {showLeaf && (
            <Box component="img" src={pub.leafUpeImage?.src} alt={pub.leafUpeImage?.alt} sx={{ maxWidth: '100%', height: 'auto', borderRadius: 1 }} />
          )}
                  </Stack>
                </ContentCard>
              )}
            </Grid>
          </Grid>
          <Grid container spacing={SPACING.card.gap}>
            {notes.map((n) => (
              <Grid item key={n.heading} xs={12} sm={6} lg={3}>
                <Paper variant="outlined" sx={{ p: 2, height: '100%' }}>
                  <Typography variant="h6" component="h2" color="text.secondary" gutterBottom>{n.heading}</Typography>
                  <Typography variant="body2">{n.text}</Typography>
                </Paper>
              </Grid>
            ))}
          </Grid>
        </Stack>
      )}
    </PageShell>
  );
};

export default FeaturedResearch;
