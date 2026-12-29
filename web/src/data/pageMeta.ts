import biophotonSections, { BIOPHOTON_BASE } from "./biophoton/navigation";
import researchers from "./biophoton/researchers";

/** Title and description of one route (content-gaps Req 11). */
export interface PageMeta {
  title: string;
  description: string;
}

export const SITE_NAME = "SSASR";
const ORG = "Sai Society for Advanced Scientific Research (SSASR)";
const suffix = (title: string) => `${title} | ${SITE_NAME}`;

/** Main-app pages (the ssasr.org conversion). Descriptions are written from each page's content. */
const mainMeta: Record<string, PageMeta> = {
  "/": {
    title: ORG,
    description:
      "SSASR is a charitable nonprofit society at Sathya Sai Grama, Muddenahalli, that supports scientific research as a service to society.",
  },
  "/about": { title: suffix("About SSASR"), description: "History, vision and objectives of the Sai Society for Advanced Scientific Research." },
  "/members": { title: suffix("Members and Patrons"), description: "Members and patrons of the Sai Society for Advanced Scientific Research." },
  "/research-projects": { title: suffix("Research Projects"), description: "Research projects carried out and supported by SSASR." },
  "/research-team": { title: suffix("Research Team"), description: "The researchers and scholars working on SSASR research projects." },
  "/publications": { title: suffix("Publications"), description: "Papers and patents by SSASR researchers." },
  "/current-research": { title: suffix("Current Research"), description: "Current SSASR research on biophoton emission and plant electrophysiology." },
  "/biophoton-lab-setup": {
    title: suffix("Biophoton Research and BPE Lab Setup"),
    description: "How SSASR set up its laboratory for measuring ultra-weak photon emission from living organisms.",
  },
  "/plant-electrophysiology": {
    title: suffix("Plant Electrophysiological Experiments"),
    description: "SSASR experiments on electrical signals in plants.",
  },
  "/polyhouse": { title: suffix("Polyhouse Construction"), description: "The SSASR polyhouse for growing experimental plants under controlled conditions." },
  "/gallery": { title: suffix("Gallery"), description: "Photographs of SSASR laboratories, instruments, events and visitors." },
  "/contact": { title: suffix("Contact"), description: "Address, phone, email and feedback form of the Sai Society for Advanced Scientific Research." },
};

const biophotonHome: PageMeta = {
  title: suffix("BioPhoton Research"),
  description:
    "SSASR's research on ultra-weak photon emission (biophotons): research areas, technology, facilities, researchers, publications and ways to collaborate.",
};

/**
 * BioPhoton sub-pages: built from the navigation data, so a new page gets its metadata with its menu entry.
 * The section is part of the title because labels repeat across sections (for example "Imaging").
 */
const biophotonMeta: Record<string, PageMeta> = Object.fromEntries(
  biophotonSections.flatMap((section) =>
    section.items.map((item) => [
      item.path,
      {
        title: suffix(`${item.label} – ${section.label}`),
        description: `${item.label}, in the ${section.label} section of SSASR's BioPhoton research site on ultra-weak photon emission.`,
      },
    ]),
  ),
);

export const pageMeta: Record<string, PageMeta> = {
  ...mainMeta,
  [BIOPHOTON_BASE]: biophotonHome,
  ...biophotonMeta,
};

export const notFoundMeta: PageMeta = {
  title: suffix("Page Not Found"),
  description: "The page you were looking for could not be found on the SSASR website.",
};

const profilePrefix = `${BIOPHOTON_BASE}/researchers/`;

/** Metadata for any path: listed routes, researcher profiles, then the not-found page. */
export function resolveMeta(path: string): PageMeta {
  const clean = path.length > 1 ? path.replace(/\/+$/, "") : path;
  const listed = pageMeta[clean];
  if (listed) return listed;
  if (clean.startsWith(profilePrefix)) {
    const person = researchers.find((r) => r.id === clean.slice(profilePrefix.length));
    if (person) {
      return {
        title: suffix(`${person.name} – Researchers`),
        description: `${person.name}, ${person.role}, ${person.affiliation}. Research interests, projects and publications.`,
      };
    }
  }
  return notFoundMeta;
}
