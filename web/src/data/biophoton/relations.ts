import type { Equipment, Project, Publication } from "./types";

/**
 * Cross-references between BioPhoton records are stored as ids (content-gaps Req 3.6).
 * These helpers derive the related records so nothing is listed twice. They take the
 * arrays as arguments, so they stay pure and avoid import cycles between data modules.
 * Ids that do not resolve are skipped; the data-integrity test reports them.
 */

const byIds = <T extends { id: string }>(all: T[], ids: string[] | undefined): T[] => {
  if (!ids || ids.length === 0) return [];
  const map = new Map(all.map((item) => [item.id, item]));
  return ids.map((id) => map.get(id)).filter((item): item is T => item !== undefined);
};

/** Projects a researcher leads or works on, in project order. */
export function projectsForResearcher(projects: Project[], researcherId: string): Project[] {
  return projects.filter(
    (p) => p.principalInvestigator === researcherId || p.researchers.includes(researcherId),
  );
}

/** Publications linked to any of the researcher's projects, without duplicates, in publication order. */
export function publicationsForResearcher(
  projects: Project[],
  publications: Publication[],
  researcherId: string,
): Publication[] {
  const ids = new Set(projectsForResearcher(projects, researcherId).flatMap((p) => p.publications ?? []));
  return publications.filter((pub) => ids.has(pub.id));
}

/** Publications of one project, in the order the project lists them. */
export function publicationsForProject(publications: Publication[], project: Project): Publication[] {
  return byIds(publications, project.publications);
}

/** Equipment housed in a facility, in equipment order. */
export function equipmentForFacility(equipment: Equipment[], facilityId: string): Equipment[] {
  return equipment.filter((e) => e.facility === facilityId);
}

/** Projects carried out at a facility, in project order. */
export function projectsForFacility(projects: Project[], facilityId: string): Project[] {
  return projects.filter((p) => p.facility === facilityId);
}
