import PageShell from '../../components/biophoton/PageShell';
import ResearcherDirectory from '../../components/biophoton/ResearcherDirectory';
import {
  directoryText,
  expertiseAreaLabels,
  peopleGroups,
  researcherPath,
  roleFilters,
} from '../../data/biophoton/researcherDirectory';
import researchers from '../../data/biophoton/researchers';

const expertiseOptions = Object.entries(expertiseAreaLabels).map(([id, label]) => ({ id, label }));

/** All researchers with search and filters (content-gaps Req 5.4, 5.6). */
const ResearchersDirectory = () => (
  <PageShell
    title="Find a Researcher"
    subtitle="Search SSASR researchers and collaborators by name, expertise or technology"
    breadcrumbs={[{ label: 'Researchers', to: '/biophoton/researchers/scientists' }, { label: 'Find a Researcher' }]}
  >
    <ResearcherDirectory
      people={researchers}
      groups={peopleGroups}
      expertiseOptions={expertiseOptions}
      roles={roleFilters}
      text={directoryText}
      profilePath={researcherPath}
    />
  </PageShell>
);

export default ResearchersDirectory;
