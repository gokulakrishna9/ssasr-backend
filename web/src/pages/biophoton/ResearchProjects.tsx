import { Alert, Paper, Stack, Typography } from '@mui/material';
import CmsOr from '../../cms/CmsOr';
import PageShell from '../../components/biophoton/PageShell';
import ProjectStatusChip from '../../components/biophoton/ProjectStatusChip';
import PublicationCard from '../../components/biophoton/PublicationCard';
import projects, { projectStatusLabels } from '../../data/biophoton/projects';
import publications from '../../data/biophoton/publications';
import researchers from '../../data/biophoton/researchers';

const patent = publications.find((p) => p.type === 'patent');
const nameOf = (id: string | undefined) => researchers.find((r) => r.id === id)?.name;

const ResearchProjects = () => (
  <PageShell title="Research Projects" subtitle="Current SSASR research programmes">
    <Stack spacing={4}>
      <CmsOr
        placement="TOP"
        fallback={
          <>
          {projects.map((project) => {
            const pi = nameOf(project.principalInvestigator);
            return (
              <Paper key={project.id} variant="outlined" component="section" sx={{ p: 3 }}>
                <Typography variant="h5" component="h2" gutterBottom>{project.title}</Typography>
                {project.status && (
                  <ProjectStatusChip
                    status={project.status}
                    label={projectStatusLabels[project.status]}
                    sx={{ mb: 2 }}
                  />
                )}
                <Typography variant="body1">
                  {pi && `Principal Investigator: ${pi}. `}
                  {project.summary}
                </Typography>
              </Paper>
            );
          })}
          </>
        }
      />
      {patent && (
        <>
          <PublicationCard
            type={patent.type}
            title={patent.title}
            authors={patent.authors}
            year={patent.year}
            journal={patent.patentOffice}
            doi={patent.doi}
            abstract={patent.abstract}
          />
          <CmsOr
            placement="BOTTOM"
            fallback={
              patent.verificationNote && (
                <Alert severity="warning">Patent number and date pending confirmation. {patent.verificationNote}</Alert>
              )
            }
          />
        </>
      )}
    </Stack>
  </PageShell>
);

export default ResearchProjects;
