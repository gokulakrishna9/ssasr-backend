import type { Project, ProjectStatus } from "./types";

/** Visible text for each project status (content-gaps Req 3.2). */
export const projectStatusLabels: Record<ProjectStatus, string> = {
  concept: "Concept",
  "fundamental-research": "Fundamental Research",
  "technology-development": "Technology Development",
  validation: "Validation",
  prototype: "Prototype",
  pilot: "Pilot",
  translation: "Translation",
  completed: "Completed",
};

/**
 * SSASR research projects. Text moved unchanged from ResearchProjects.tsx.
 * `status` stays unset until the content owner confirms it (design A7; open-decisions.md).
 */
const projects: Project[] = [
  {
    id: "upe-plant-stress",
    title: "UPE and plant stress programme",
    shortTitle: "UPE and plant stress",
    researchArea: "plant-science",
    // No source names a principal investigator; the researchers are the 2025 paper's SSASR-linked authors.
    researchers: ["anil-chandra", "ramya-raghavan", "prabhakar-gouripeddi", "ankush-prasad"],
    facility: "bpe-lab",
    summary:
      "This programme studies ultra-weak photon emission (UPE) as a potential optical indicator of stress in plants. Work on Arabidopsis thaliana uses photomultiplier tube (PMT) photon detection together with bandpass optical filters to characterise spectral changes in emission after mechanical injury. It is carried out at the SSASR Biophoton Research Lab.",
    publications: ["chandra-2025-arabidopsis"],
  },
  {
    id: "thought-to-speech",
    title: "Thought-to-Speech",
    shortTitle: "Thought-to-Speech",
    researchArea: "biomedical-research",
    principalInvestigator: "hr-naidu",
    researchers: ["hr-naidu"],
    summary:
      "The project aims to build a communication system for locked-in patients based on ultra-weak photon emission from the human brain. It has resulted in a US patent and is ongoing.",
    publications: ["hr-naidu-tts-patent"],
  },
];

export default projects;
