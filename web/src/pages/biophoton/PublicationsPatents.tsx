import Alert from "@mui/material/Alert";
import Stack from "@mui/material/Stack";
import { useCmsPage } from '../../cms/CmsContext';
import CmsSections from '../../cms/CmsSections';
import PageShell from "../../components/biophoton/PageShell";
import PublicationCard from "../../components/biophoton/PublicationCard";
import publications from "../../data/biophoton/publications";

const PublicationsPatents = () => {
  const list = publications.filter((p) => p.type === "patent");
  const cms = useCmsPage();
  return (
    <PageShell title="Patents">
      {list.length === 0 ? (
        <Alert severity="info">No patents are listed yet.</Alert>
      ) : (
        <Stack spacing={2}>
          {list.map((p) => (
            <Stack key={p.id} spacing={1}>
              <PublicationCard
                title={p.title}
                authors={p.authors}
                year={p.year}
                journal={p.journal}
                doi={p.doi}
                type={p.type}
                abstract={p.abstract}
              />
              {p.verificationNote && !cms && (
                <Alert severity="warning">{p.verificationNote}</Alert>
              )}
            </Stack>
          ))}
        </Stack>
      )}
      {/* With a CMS answer the notes are its Sections, after the list. */}
      <CmsSections placement="BOTTOM" />
    </PageShell>
  );
};

export default PublicationsPatents;
