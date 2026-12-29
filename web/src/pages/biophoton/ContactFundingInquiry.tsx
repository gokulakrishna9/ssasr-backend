import { Link, Stack, Typography } from '@mui/material';
import PageShell from '../../components/biophoton/PageShell';
import ContentCard from '../../components/ContentCard';
import EnquiryForm from '../../components/biophoton/EnquiryForm';
import { ENQUIRY_ADDRESS, enquiryText, supportForm } from '../../data/biophoton/enquiryForms';

const mailtoHref = `mailto:${ENQUIRY_ADDRESS}?subject=${encodeURIComponent(supportForm.subject)}`;

const ContactFundingInquiry = () => (
  <PageShell
    title="Funding Inquiry"
    subtitle="Support SSASR research programmes, equipment and researchers."
    breadcrumbs={[{ label: 'Home', to: '/' }, { label: 'Contact' }, { label: 'Funding Inquiry' }]}
  >
    <ContentCard>
    <Stack spacing={3} sx={{ maxWidth: 1100 }}>
      <Typography>
        Individuals, foundations, philanthropists and organisations interested in supporting
        SSASR research are invited to get in touch. Funding amounts shown on this website are
        illustrative, so please confirm actual requirements with SSASR before making a commitment.
      </Typography>
      <Typography>
        Fill in the form below to write an email to SSASR, or email{' '}
        <Link href={mailtoHref}>{ENQUIRY_ADDRESS}</Link> directly with the subject line{' '}
        <strong>{supportForm.subject}</strong>. Tell us which programme or area interests you and how
        you would like to contribute.
      </Typography>
      <EnquiryForm
        fields={supportForm.fields}
        mailto={ENQUIRY_ADDRESS}
        subject={supportForm.subject}
        submitLabel={supportForm.submitLabel}
        text={enquiryText}
      />
    </Stack>
    </ContentCard>
  </PageShell>
);
export default ContactFundingInquiry;
