import { useParams } from 'react-router-dom';
import Alert from '@mui/material/Alert';
import Avatar from '@mui/material/Avatar';
import Chip from '@mui/material/Chip';
import Link from '@mui/material/Link';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import Grid from '@mui/material/Grid';
import { Link as RouterLink } from 'react-router-dom';
import ContentCard from '../../components/ContentCard';
import PageShell from '../../components/biophoton/PageShell';
import ProjectStatusChip from '../../components/biophoton/ProjectStatusChip';
import PublicationCard from '../../components/biophoton/PublicationCard';
import { SPACING } from '../../layout';
import projects, { projectStatusLabels } from '../../data/biophoton/projects';
import publications from '../../data/biophoton/publications';
import { projectsForResearcher, publicationsForResearcher } from '../../data/biophoton/relations';
import { expertiseAreaLabels, peopleGroups } from '../../data/biophoton/researcherDirectory';
import researchers from '../../data/biophoton/researchers';

const initials = (name: string) => {
  const w = name.trim().split(/\s+/);
  return (w[0][0] + (w.length > 1 ? w[w.length - 1][0] : '')).toUpperCase();
};

/**
 * One researcher's profile at /biophoton/researchers/:researcherId (content-gaps Req 5.2).
 * The router renders NotFoundPage for unknown ids, so `researcher` is always found here.
 * Only fields that are present are shown; "verify" notes stay visible.
 */
const ResearcherProfile = () => {
  const { researcherId } = useParams();
  const researcher = researchers.find((r) => r.id === researcherId);
  if (!researcher) return null;

  const group = peopleGroups.find((g) => g.category === researcher.category)?.heading;
  const ownProjects = projectsForResearcher(projects, researcher.id);
  const ownPublications = publicationsForResearcher(projects, publications, researcher.id);
  const links = [
    researcher.orcid && { label: `ORCID: ${researcher.orcid}`, href: `https://orcid.org/${researcher.orcid}` },
    researcher.googleScholar && { label: 'Google Scholar', href: researcher.googleScholar },
    researcher.researchGate && { label: 'ResearchGate', href: researcher.researchGate },
  ].filter((l): l is { label: string; href: string } => Boolean(l));

  return (
    <PageShell
      title={researcher.name}
      subtitle={researcher.role}
      breadcrumbs={[
        { label: 'Researchers', to: '/biophoton/researchers/directory' },
        { label: researcher.name },
      ]}
    >
      <Grid container spacing={SPACING.card.gap} alignItems="flex-start">
        <Grid item xs={12} md={4}>
          <ContentCard>
            <Stack spacing={2} alignItems="flex-start">
              {researcher.photo ? (
                <Avatar src={researcher.photo} alt={researcher.name} sx={{ width: 120, height: 120 }} />
              ) : (
                <Avatar sx={{ width: 120, height: 120, bgcolor: 'primary.main', fontSize: '2rem' }}>
                  {initials(researcher.name)}
                </Avatar>
              )}
              <Typography variant="body1">{researcher.affiliation}</Typography>
              {group && <Typography variant="body2" color="text.secondary">{group}</Typography>}
              {researcher.email && (
                <Typography variant="body2">
                  Email: <Link href={`mailto:${researcher.email}`}>{researcher.email}</Link>
                </Typography>
              )}
              {links.map((l) => (
                <Typography key={l.href} variant="body2">
                  <Link href={l.href} target="_blank" rel="noopener noreferrer">{l.label}</Link>
                </Typography>
              ))}
              {researcher.verificationNote && <Alert severity="warning">{researcher.verificationNote}</Alert>}
            </Stack>
          </ContentCard>
        </Grid>
        <Grid item xs={12} md={8}>
          <Stack spacing={SPACING.card.gap} useFlexGap>
            {researcher.bio && (
              <ContentCard>
                <Typography variant="h5" component="h2" gutterBottom>About</Typography>
                <Typography variant="body1">{researcher.bio}</Typography>
              </ContentCard>
            )}
            {((researcher.researchInterests ?? []).length > 0 || (researcher.expertiseAreas ?? []).length > 0) && (
              <ContentCard>
                <Typography variant="h5" component="h2" gutterBottom>Research interests</Typography>
                <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
                  {(researcher.expertiseAreas ?? []).map((a) => (
                    <Chip key={a} color="secondary" size="small" label={expertiseAreaLabels[a]} />
                  ))}
                  {(researcher.researchInterests ?? []).map((i) => (
                    <Chip key={i} size="small" variant="outlined" label={i} />
                  ))}
                </Stack>
              </ContentCard>
            )}
            {(researcher.education ?? []).length > 0 && (
              <ContentCard>
                <Typography variant="h5" component="h2" gutterBottom>Education</Typography>
                <ul>
                  {(researcher.education ?? []).map((e) => <li key={e}><Typography variant="body2">{e}</Typography></li>)}
                </ul>
              </ContentCard>
            )}
            {ownProjects.length > 0 && (
              <ContentCard>
                <Typography variant="h5" component="h2" gutterBottom>Projects</Typography>
                <Stack spacing={1.5}>
                  {ownProjects.map((p) => (
                    <Stack key={p.id} direction="row" spacing={1} alignItems="center" useFlexGap flexWrap="wrap">
                      <Link component={RouterLink} to="/biophoton/research/research-projects">{p.title}</Link>
                      {p.principalInvestigator === researcher.id && (
                        <Typography variant="body2" color="text.secondary">(Principal Investigator)</Typography>
                      )}
                      {p.status && <ProjectStatusChip status={p.status} label={projectStatusLabels[p.status]} />}
                    </Stack>
                  ))}
                </Stack>
              </ContentCard>
            )}
            {ownPublications.map((pub) => (
              <PublicationCard
                key={pub.id}
                type={pub.type}
                title={pub.title}
                authors={pub.authors}
                year={pub.year}
                journal={pub.journal ?? pub.patentOffice}
                doi={pub.doi}
              />
            ))}
          </Stack>
        </Grid>
      </Grid>
    </PageShell>
  );
};

export default ResearcherProfile;
