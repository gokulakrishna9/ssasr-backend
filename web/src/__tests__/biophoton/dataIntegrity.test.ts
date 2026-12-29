import { describe, expect, it } from "vitest";
import equipment from "../../data/biophoton/equipment";
import facilities from "../../data/biophoton/facilities";
import news from "../../data/biophoton/news";
import projects from "../../data/biophoton/projects";
import publications from "../../data/biophoton/publications";
import researchAreas from "../../data/biophoton/researchAreas";
import researchers from "../../data/biophoton/researchers";

/** Content-gaps Req 3.6: records refer to each other by id, so every id must be unique and resolve. */

const modules: Record<string, { id: string }[]> = {
  equipment,
  facilities,
  news,
  projects,
  publications,
  researchAreas,
  researchers,
};

const duplicates = (ids: string[]) => ids.filter((id, i) => ids.indexOf(id) !== i);
const idSet = (records: { id: string }[]) => new Set(records.map((r) => r.id));
const unresolved = (ids: (string | undefined)[], known: Set<string>) =>
  ids.filter((id): id is string => id !== undefined && !known.has(id));

describe("BioPhoton data integrity", () => {
  it.each(Object.entries(modules))("%s has unique, non-empty ids", (_name, records) => {
    const ids = records.map((r) => r.id);
    expect(ids.every((id) => id.trim().length > 0)).toBe(true);
    expect(duplicates(ids)).toEqual([]);
  });

  it("every project reference resolves", () => {
    const people = idSet(researchers);
    for (const p of projects) {
      expect(unresolved([p.principalInvestigator, ...p.researchers], people), p.id).toEqual([]);
      expect(unresolved([p.researchArea], idSet(researchAreas)), p.id).toEqual([]);
      expect(unresolved([p.facility], idSet(facilities)), p.id).toEqual([]);
      expect(unresolved(p.publications ?? [], idSet(publications)), p.id).toEqual([]);
    }
  });

  it("every equipment reference resolves", () => {
    for (const e of equipment) {
      expect(unresolved([e.facility], idSet(facilities)), e.id).toEqual([]);
      expect(unresolved(e.projectsEnabled ?? [], idSet(projects)), e.id).toEqual([]);
    }
  });

  it("a project's principal investigator is also one of its researchers", () => {
    for (const p of projects) {
      if (p.principalInvestigator) expect(p.researchers, p.id).toContain(p.principalInvestigator);
    }
  });
});
