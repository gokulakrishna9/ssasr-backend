import researchAreas from "./researchAreas";
import type { EnquiryField } from "./types";

/**
 * Enquiry forms (content-gaps Req 16). There is no back end: a valid form opens the visitor's email
 * program with a pre-filled message to info@ssasr.org (Req 16.4). Attachments, routing and stored
 * enquiries are deferred (Req 16.5).
 * Country is a text field, not a dropdown of every country, to keep the form light.
 */

export const ENQUIRY_ADDRESS = "info@ssasr.org";

const researchAreaOptions = [...researchAreas.map((a) => a.title), "Other or not sure"];

export interface EnquiryFormDefinition {
  id: string;
  /** Email subject: the subject the pages already asked visitors to use. */
  subject: string;
  fields: EnquiryField[];
  submitLabel: string;
}

export const collaborationForm: EnquiryFormDefinition = {
  id: "collaboration",
  subject: "Research Collaboration Enquiry",
  submitLabel: "Write the email",
  fields: [
    { name: "name", label: "Name", type: "text", required: true },
    { name: "organisation", label: "Organisation", type: "text", required: true },
    { name: "country", label: "Country", type: "text", required: false },
    { name: "email", label: "Email", type: "email", required: true },
    {
      name: "organisationType",
      label: "Organisation type",
      type: "select",
      required: false,
      options: ["University", "Research institute", "Hospital", "Company", "Agricultural organisation", "Foundation or CSR", "Other"],
    },
    { name: "researchArea", label: "Research area", type: "select", required: false, options: researchAreaOptions },
    {
      name: "collaborationType",
      label: "Collaboration type",
      type: "multiselect",
      required: false,
      options: ["Joint research", "Shared instrumentation", "Student or researcher exchange", "Technology development", "Validation studies", "Data and computation"],
    },
    { name: "projectIdea", label: "Project idea", type: "textarea", required: true },
    { name: "contribution", label: "Proposed contribution", type: "textarea", required: false },
    { name: "consent", label: "SSASR may use these details to reply to my enquiry.", type: "checkbox", required: true },
  ],
};

/** Forms of support named by the owner's review (Req 2.3). */
export const supportOptions = ["Funding", "Sharing equipment", "Research guidance", "Technical advice", "Collaboration"];

export const supportForm: EnquiryFormDefinition = {
  id: "support",
  // Unchanged until open decision Q4 (Fund Research or Support Research) is answered.
  subject: "Funding Inquiry",
  submitLabel: "Write the email",
  fields: [
    { name: "name", label: "Name", type: "text", required: true },
    { name: "organisation", label: "Organisation", type: "text", required: false },
    { name: "country", label: "Country", type: "text", required: false },
    { name: "email", label: "Email", type: "email", required: true },
    { name: "phone", label: "Phone", type: "tel", required: false },
    {
      name: "supporterType",
      label: "You are",
      type: "select",
      required: false,
      options: ["Individual", "Corporate / CSR", "Foundation", "Institution"],
    },
    { name: "supportForm", label: "Form of support", type: "multiselect", required: false, options: supportOptions },
    { name: "researchArea", label: "Research area", type: "select", required: false, options: researchAreaOptions },
    { name: "message", label: "Message", type: "textarea", required: true },
    { name: "consent", label: "SSASR may use these details to reply to my enquiry.", type: "checkbox", required: true },
  ],
};

/** Text of the form component (passed as props). */
export const enquiryText = {
  required: (label: string) => `${label} is required`,
  invalidEmail: 'Email must contain "@"',
  consentRequired: "Please tick this box so SSASR can reply",
  sentHeading: "Your email is ready",
  sentBody: (address: string) =>
    `Your email program should open with the message below. If it did not, copy the message and send it to ${address}.`,
  copyLabel: "Copy message",
  copiedLabel: "Copied",
  editLabel: "Edit the form",
  privacyLabel: "Privacy policy",
};
