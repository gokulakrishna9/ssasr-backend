import type { OpportunityRow } from "./types";

/**
 * Translation opportunity map (content-gaps Req 10.1, 10.2).
 * Source: project_docs/.../WEBPAGE DESIGN.docx §22, rows and disclaimer unchanged.
 */
export const opportunityColumns = [
  { key: "capability", label: "SSASR capability" },
  { key: "opportunity", label: "Potential research or technology opportunity" },
] as const;

export const opportunityMap: OpportunityRow[] = [
  { capability: "UPE detection", opportunity: "Biological research" },
  { capability: "Spectral UPE", opportunity: "Stress characterisation" },
  { capability: "UPE imaging", opportunity: "Spatial biological phenotyping" },
  { capability: "AI with UPE", opportunity: "Automated signal classification" },
  { capability: "Plant UPE", opportunity: "Precision agriculture research" },
  { capability: "Human UPE", opportunity: "Biophotonics research" },
  { capability: "Molecular validation", opportunity: "Mechanistic biology" },
  { capability: "Computational analysis", opportunity: "Predictive biological models" },
];

export const opportunityDisclaimer =
  "These represent research and technology-development opportunities. Translation into clinical, agricultural or commercial products requires further validation, regulatory assessment and independent testing.";

/**
 * Questions a Technology page answers where approved content exists (Req 10.3; developer brief Table 20).
 * Answers are filled only from approved sources; a question without an answer is not shown.
 */
export const technologyQuestions = [
  { key: "what", question: "What is the technology?" },
  { key: "problem", question: "What problem does it address?" },
  { key: "shown", question: "What has SSASR demonstrated?" },
  { key: "difficulty", question: "What is technically difficult?" },
  { key: "nextMilestone", question: "What is the next milestone?" },
  { key: "needs", question: "What is required?" },
] as const;

export type TechnologyQuestionKey = (typeof technologyQuestions)[number]["key"];

/** Approved answers per Technology page id (navigation item id). Empty until content is approved. */
export const technologyAnswers: Partial<Record<string, Partial<Record<TechnologyQuestionKey, string>>>> = {};
