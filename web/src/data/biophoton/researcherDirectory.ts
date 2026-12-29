import { BIOPHOTON_BASE } from "./navigation";
import type { ExpertiseArea, ResearcherCategory } from "./types";

/** URL of a researcher's profile page (content-gaps Req 5.2, design A1). */
export const researcherPath = (id: string): string => `${BIOPHOTON_BASE}/researchers/${id}`;

/** Visible names of the expertise areas (SSASR Members.docx §11). */
export const expertiseAreaLabels: Record<ExpertiseArea, string> = {
  biophysics: "Biophysics",
  "biophotonics-upe": "Biophotonics / UPE",
  "plant-science": "Plant Science",
  "molecular-life-sciences": "Molecular & Life Sciences",
  "computational-science": "Computational Science",
  "biomedical-research": "Biomedical Research",
};

export interface RoleFilter {
  id: string;
  label: string;
  categories: ResearcherCategory[];
}

/** Role filter of the directory (content-gaps Req 5.4). */
export const roleFilters: RoleFilter[] = [
  { id: "leadership", label: "Leadership", categories: ["ssasr-leadership"] },
  { id: "scientist", label: "Scientist", categories: ["ssasr-scientific-team"] },
  { id: "scholar", label: "Research Scholar", categories: ["research-scholar"] },
  { id: "collaborator", label: "Collaborator", categories: ["academic-collaborator", "international-collaborator"] },
];

export interface PeopleGroup {
  category: ResearcherCategory;
  heading: string;
}

/**
 * The five groupings, in display order (content-gaps Req 5.6; SSASR Members.docx §10).
 * Nobody is labelled an SSASR member: there is no approved membership list.
 */
export const peopleGroups: PeopleGroup[] = [
  { category: "ssasr-leadership", heading: "SSASR Leadership" },
  { category: "ssasr-scientific-team", heading: "SSASR Scientific Team" },
  { category: "research-scholar", heading: "Research Scholars" },
  { category: "academic-collaborator", heading: "Academic Collaborators" },
  { category: "international-collaborator", heading: "International Collaborators" },
];

/** Text of the directory page and the home page section (Req 5.4, 5.5). */
export const directoryText = {
  searchLabel: "Search researchers, expertise or technology",
  expertiseLabel: "Expertise",
  roleLabel: "Role",
  allLabel: "All",
  resultCount: (n: number) => (n === 1 ? "1 researcher shown" : `${n} researchers shown`),
  noResults: "No researchers match your search.",
  homeHeading: "The People Behind the Research",
  homeIntro:
    "SSASR brings together researchers working across physical sciences, life sciences, computational science and emerging biological technologies.",
  homeLinkLabel: "Meet the full research team",
};
