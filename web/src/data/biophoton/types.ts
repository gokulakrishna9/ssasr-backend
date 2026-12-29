/** An image reference. Images are only rendered when `copyrightCleared` is true. */
export interface ImageRef {
  src: string;
  alt: string;
  copyrightCleared?: boolean;
  copyrightNote?: string;
  identificationNote?: string;
  assetType?: string;
}

export type NewsType = "news" | "event" | "workshop" | "announcement";

export interface NewsItem {
  id: string;
  type: NewsType;
  title: string;
  date: string;
  summary: string;
  image?: ImageRef | null;
}

export interface ResearchArea {
  id: string;
  title: string;
  description: string;
  image?: ImageRef | null;
}

export interface Facility {
  id: string;
  name: string;
  shortName: string;
  description: string;
  operationalSince?: string;
  equipment: string[];
  images?: ImageRef[];
}

export type PublicationType = "journal-article" | "review" | "book" | "patent" | "report";

export interface Publication {
  id: string;
  type: PublicationType;
  title: string;
  authors: string;
  year: number;
  journal?: string;
  volume?: string;
  issue?: string;
  pages?: string;
  doi?: string;
  abstract?: string;
  patentOffice?: string;
  country?: string;
  verificationNote?: string;
  graphicalAbstract?: ImageRef;
  leafUpeImage?: ImageRef;
  evidence?: PublicationEvidence;
}

/** Publication fields that present a paper as evidence (content-gaps Req 6). */
export interface PublicationEvidence {
  model?: string;
  stress?: string;
  technology?: string;
  demonstrated?: string;
  limitation?: string;
  nextStep?: string;
}
export type ResearcherCategory =
  | "ssasr-leadership"
  | "ssasr-scientific-team"
  | "research-scholar"
  | "academic-collaborator"
  | "international-collaborator";

export interface Researcher {
  id: string;
  name: string;
  role: string;
  affiliation: string;
  category: ResearcherCategory;
  bio?: string;
  photo?: string;
  email?: string;
  orcid?: string;
  identificationNote?: string;
  verificationNote?: string;
  /** 5 to 8 keywords (content-gaps Req 5.1). */
  researchInterests?: string[];
  education?: string[];
  googleScholar?: string;
  researchGate?: string;
  expertiseAreas?: ExpertiseArea[];
  /** Shown in the home page "People Behind the Research" section (Req 5.5). */
  showOnHome?: boolean;
}

export type ExpertiseArea =
  | "biophysics"
  | "biophotonics-upe"
  | "plant-science"
  | "molecular-life-sciences"
  | "computational-science"
  | "biomedical-research";

/** Research pipeline status (content-gaps Req 3.2). "Seeking support" is a separate flag. */
export type ProjectStatus =
  | "concept"
  | "fundamental-research"
  | "technology-development"
  | "validation"
  | "prototype"
  | "pilot"
  | "translation"
  | "completed";

export interface Project {
  id: string;
  title: string;
  shortTitle: string;
  /** ResearchArea id */
  researchArea: string;
  /** Researcher id. Left unset when no source names a PI. */
  principalInvestigator?: string;
  /** Researcher ids */
  researchers: string[];
  /** Facility id */
  facility?: string;
  /** Left unset until the content owner confirms it (design A7). */
  status?: ProjectStatus;
  /** Required for "pilot" and "translation" (Req 3.5). */
  statusEvidence?: string;
  seekingSupport?: boolean;
  startDate?: string;
  researchQuestion?: string;
  summary: string;
  /** Publication ids */
  publications?: string[];
  collaborationOpportunity?: string;
  images?: ImageRef[];
}

export type EquipmentStatus = "operational" | "required" | "upgrade";

export interface Equipment {
  id: string;
  name: string;
  /** What it does; only from a source, never invented. */
  function?: string;
  /** Facility id */
  facility: string;
  researchApplications?: string[];
  currentStatus: EquipmentStatus;
  /** Project ids */
  projectsEnabled?: string[];
  manufacturer?: string;
  model?: string;
  photo?: ImageRef;
  specifications?: string[];
  /** Shown only when set; set only with owner approval (Req 4.3). */
  approvedCost?: string;
}

export interface ResearchDirection {
  id: string;
  title: string;
  question: string;
  objective: string;
  platform: string;
  collaborationNeeded: string;
  evidenceLevel: 1 | 2;
}

export interface RoadmapRow {
  current: string;
  next: string;
  longerTerm: string;
}

export interface OpportunityRow {
  capability: string;
  opportunity: string;
}

/** An image in the content catalogue (Req 13). Starts uncleared (design A4). */
export interface CatalogImage extends ImageRef {
  id: string;
  caption?: string;
  credit: string;
  /** Path of the original under ssasr/project_docs */
  sourceFile: string;
  aiGenerated?: boolean;
  /** Visible watermark text, for example "saiprakashana.org" */
  watermark?: string;
}

export type EnquiryFieldType = "text" | "email" | "tel" | "select" | "multiselect" | "textarea" | "checkbox";

export interface EnquiryField {
  name: string;
  label: string;
  type: EnquiryFieldType;
  required: boolean;
  options?: string[];
}

/** A page whose text needs the content owner's approval before it is reachable (design A6). */
export interface ApprovedPage {
  approved: boolean;
  title: string;
  sections: { heading: string; body: string[] }[];
}
