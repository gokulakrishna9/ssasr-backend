import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { ThemeProvider } from '@mui/material/styles';
import { describe, expect, it, vi } from 'vitest';
import EnquiryForm, { composeBody, mailtoUrl } from '../../components/biophoton/EnquiryForm';
import { ENQUIRY_ADDRESS, collaborationForm, enquiryText, supportForm, supportOptions } from '../../data/biophoton/enquiryForms';
import ContactFundingInquiry from '../../pages/biophoton/ContactFundingInquiry';
import ContactResearchCollaboration from '../../pages/biophoton/ContactResearchCollaboration';
import { theme } from '../../theme/theme';

/** Content-gaps Req 16: enquiry forms that compose an email. */

const wrap = (ui: React.ReactNode) =>
  render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>{ui}</MemoryRouter>
    </ThemeProvider>,
  );

function renderForm(openMail = vi.fn()) {
  wrap(
    <EnquiryForm
      fields={collaborationForm.fields}
      mailto={ENQUIRY_ADDRESS}
      subject={collaborationForm.subject}
      submitLabel={collaborationForm.submitLabel}
      text={enquiryText}
      openMail={openMail}
    />,
  );
  return openMail;
}

const submit = () => userEvent.click(screen.getByRole('button', { name: collaborationForm.submitLabel }));

describe('EnquiryForm', () => {
  it('has the fields of Req 16.1, each with a visible label', () => {
    renderForm();
    for (const label of ['Name', 'Organisation', 'Country', 'Email', 'Project idea', 'Proposed contribution']) {
      expect(screen.getByRole('textbox', { name: new RegExp(`^${label}`) })).toBeInTheDocument();
    }
    expect(screen.getByRole('combobox', { name: /Organisation type/ })).toBeInTheDocument();
    expect(screen.getByRole('combobox', { name: /Research area/ })).toBeInTheDocument();
    expect(screen.getByRole('group', { name: 'Collaboration type' })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: /may use these details/ })).toBeInTheDocument();
  });

  it('shows inline errors linked to their fields and does not open email when required fields are empty (Req 16.3)', async () => {
    const openMail = renderForm();
    await submit();
    expect(openMail).not.toHaveBeenCalled();
    const name = screen.getByRole('textbox', { name: /^Name/ });
    expect(name).toHaveAttribute('aria-invalid', 'true');
    const describedBy = name.getAttribute('aria-describedby') as string;
    expect(document.getElementById(describedBy)).toHaveTextContent('Name is required');
    const consent = screen.getByRole('checkbox', { name: /may use these details/ });
    expect(document.getElementById(consent.getAttribute('aria-describedby') as string)).toHaveTextContent(
      enquiryText.consentRequired,
    );
  });

  it('rejects an email without "@"', async () => {
    renderForm();
    await userEvent.type(screen.getByRole('textbox', { name: /^Email/ }), 'someone.example.org');
    await submit();
    expect(screen.getByText(enquiryText.invalidEmail)).toBeInTheDocument();
  });

  it('opens a mailto: URL with the subject and every filled field, then shows the message to copy (Req 16.4)', async () => {
    const openMail = renderForm();
    await userEvent.type(screen.getByRole('textbox', { name: /^Name/ }), 'Asha Rao');
    await userEvent.type(screen.getByRole('textbox', { name: /^Organisation/ }), 'Example University & Co');
    await userEvent.type(screen.getByRole('textbox', { name: /^Email/ }), 'asha@example.org');
    await userEvent.click(screen.getByRole('checkbox', { name: 'Joint research' }));
    await userEvent.type(screen.getByRole('textbox', { name: /^Project idea/ }), 'Spectral UPE in rice?');
    await userEvent.click(screen.getByRole('checkbox', { name: /may use these details/ }));
    await submit();

    expect(openMail).toHaveBeenCalledTimes(1);
    const url = openMail.mock.calls[0][0] as string;
    expect(url.startsWith(`mailto:${ENQUIRY_ADDRESS}?subject=Research%20Collaboration%20Enquiry&body=`)).toBe(true);
    const body = decodeURIComponent(url.split('&body=')[1]);
    expect(body).toContain('Name: Asha Rao');
    expect(body).toContain('Organisation: Example University & Co');
    expect(body).toContain('Collaboration type: Joint research');
    expect(body).toContain('Project idea:\nSpectral UPE in rice?');
    expect(body).not.toContain('Country'); // empty fields are left out
    expect(body).not.toMatch(/may use these details/);

    // Fallback for visitors without an email program.
    expect(screen.getByText(enquiryText.sentHeading)).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: /To: info@ssasr.org/ })).toHaveValue(body);
    expect(screen.getByRole('button', { name: enquiryText.copyLabel })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: enquiryText.editLabel }));
    expect(screen.getByRole('textbox', { name: /^Name/ })).toHaveValue('Asha Rao');
    // Types five fields key by key: over the 5s default under full-suite load (as in routing.test.tsx).
  }, 30000);

  it('encodes every character of the body in the URL', () => {
    const body = composeBody(
      [{ name: 'm', label: 'Message', type: 'textarea', required: true }],
      { m: 'a&b=c?d#e\nf' },
    );
    const url = mailtoUrl('x@y.org', 'S & T', body);
    expect(url).toBe('mailto:x@y.org?subject=S%20%26%20T&body=Message%3A%0Aa%26b%3Dc%3Fd%23e%0Af');
  });
});

describe('enquiry pages', () => {
  it('Research Collaboration shows the collaboration form and keeps the direct email link', () => {
    wrap(<ContactResearchCollaboration />);
    expect(screen.getByRole('group', { name: 'Collaboration type' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: ENQUIRY_ADDRESS })).toHaveAttribute(
      'href',
      'mailto:info@ssasr.org?subject=Research%20Collaboration%20Enquiry',
    );
  });

  it('Funding Inquiry shows the support form with the forms of support (Req 16.2, 2.3)', () => {
    wrap(<ContactFundingInquiry />);
    const group = screen.getByRole('group', { name: 'Form of support' });
    for (const o of supportOptions) expect(within(group).getByRole('checkbox', { name: o })).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: /^Phone/ })).not.toBeRequired();
    expect(supportForm.subject).toBe('Funding Inquiry');
  });
});
