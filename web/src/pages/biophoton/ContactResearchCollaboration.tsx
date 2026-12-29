import { Link, Stack, Typography } from '@mui/material';
import PageShell from '../../components/biophoton/PageShell';
import ContentCard from '../../components/ContentCard';
import EnquiryForm from '../../components/biophoton/EnquiryForm';
import { ENQUIRY_ADDRESS, collaborationForm, enquiryText } from '../../data/biophoton/enquiryForms';

const mailtoHref = `mailto:${ENQUIRY_ADDRESS}?subject=${encodeURIComponent(collaborationForm.subject)}`;

const ContactResearchCollaboration = () => (
  <PageShell
    title="Research Collaboration"
    subtitle="Work with SSASR on biophotonics and ultra-weak photon emission research."
    breadcrumbs={[{ label: 'Home', to: '/' }, { label: 'Contact' }, { label: 'Research Collaboration' }]}
  >
    <ContentCard>
    <Stack spacing={3} sx={{ maxWidth: 1100 }}>
      <Typography>
        SSASR welcomes enquiries from universities, research institutes and industry partners
        interested in joint research, shared instrumentation, student exchange or technology
        development in biophotonics, biophysics, life sciences and computational science.
      </Typography>
      <Typography>
        Fill in the form below to write an email to SSASR, or email{' '}
        <Link href={mailtoHref}>{ENQUIRY_ADDRESS}</Link> directly with the subject line{' '}
        <strong>{collaborationForm.subject}</strong>. Briefly describe your organisation, the proposed
        research area and the kind of collaboration you have in mind.
      </Typography>
      <EnquiryForm
        fields={collaborationForm.fields}
        mailto={ENQUIRY_ADDRESS}
        subject={collaborationForm.subject}
        submitLabel={collaborationForm.submitLabel}
        text={enquiryText}
      />
    </Stack>
    </ContentCard>
  </PageShell>
);
export default ContactResearchCollaboration;
