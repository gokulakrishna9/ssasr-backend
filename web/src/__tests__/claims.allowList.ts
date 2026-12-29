/**
 * Allowed uses of Claim_List terms in visitor-facing text (content-gaps Req 12, design A10).
 * Key: file under src/, then the Claim_List term. Value: why the use is supported.
 * Add an entry only with a reason or a source. Entries that no longer match fail the test, so the list stays current.
 */
export const CLAIM_ALLOW_LIST: Record<string, Partial<Record<string, string>>> = {
  'data/biophoton/images.ts': {
    diagnostic: 'Internal copyrightNote flagging claims inside an image; never rendered',
    'non-invasive': 'Internal copyrightNote flagging claims inside an image; never rendered',
    'early detection': 'Internal copyrightNote flagging claims inside an image; never rendered',
  },
  'data/biophoton/navigation.ts': {
    clinical: 'Menu label of the Clinical collaboration page, which states that clinical questions are under investigation',
    patent: 'Menu label of the Patents publications page',
  },
  'data/biophoton/opportunities.ts': {
    clinical: 'Disclaimer: translation into clinical products needs further validation (WEBPAGE DESIGN.docx §22)',
    commercial: 'Same disclaimer, about commercial products',
  },
  'data/biophoton/projects.ts': {
    patent: 'Thought-to-Speech US patent US 10,902,840 B2 (src/data/publications.ts)',
  },
  'data/biophoton/publications.ts': {
    patent: 'Thought-to-Speech patent record, with a note that the number and date are to be confirmed',
  },
  'data/biophoton/researchAreas.ts': {
    'non-invasive': 'Qualified as "potential" and "future"; context is optical measurement of UPE',
    patent: 'Thought-to-Speech US patent US 10,902,840 B2',
  },
  'data/biophoton/researchers.ts': {
    diagnostic: 'Names a research field ("diagnostic imaging") in Prof. Prasad\'s profile',
    'non-invasive': 'Describes a research interest of a scholar, not a claim about SSASR technology',
    patent: 'Thought-to-Speech US patent US 10,902,840 B2',
  },
  'data/pageMeta.ts': {
    patent: 'Describes the Publications page, which lists the US patent',
  },
  'data/publications.ts': {
    patent: 'Main-app (ssasr.org) record of US patent US 10,902,840 B2',
  },
  'data/society.ts': {
    commercial: 'Main-app (ssasr.org) text contrasting SSASR with commercial research; not a claim',
  },
  'pages/HomePage.tsx': {
    patent: 'Main-app (ssasr.org) text describing the Publications page',
  },
  'pages/biophoton/CollaborateClinical.tsx': {
    clinical: 'States that clinical-relevance questions are under investigation, with a pre-clinical label',
  },
  'pages/biophoton/CollaborateIndustry.tsx': {
    validated: 'Conditional: "once SSASR technologies have been validated"',
  },
  'pages/biophoton/FundResearchFundingOpportunities.tsx': {
    diagnostic:
      'Programme name "Plant Stress Diagnostics" is fixed by ssasr-biophoton-website Req 16.1. OWNER TO REVIEW: rename to "Plant Stress Research"?',
    'non-invasive': 'Context defined: optical approaches for plant stress research',
  },
  'pages/biophoton/ImpactResearchImpact.tsx': {
    patent: 'Counts the one US patent, with "details pending confirmation"',
  },
  'pages/biophoton/PublicationsPatents.tsx': {
    patent: 'Empty-state text of the Patents page',
  },
  'pages/biophoton/TranslationIndustryOpportunities.tsx': {
    commercial: 'Negation: "SSASR makes no commercial claims"',
  },
  'pages/biophoton/TranslationPrototypes.tsx': {
    commercial: 'Negation: "a research instrument, not a commercial product"',
  },
  'pages/biophoton/TranslationTechnologyPipeline.tsx': {
    commercial: 'Disclaimer: translation into commercial products needs further validation',
  },
  'pages/biophoton/TranslationValidation.tsx': {
    validated: 'Negation: "not a record of completed validation"',
  },
};
