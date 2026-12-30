import fs from 'node:fs';
import path from 'node:path';
import fc from 'fast-check';
import navigationSections, { BIOPHOTON_BASE } from '../../data/biophoton/navigation';
import { createBiophotonRoutes, findBiophotonPage } from '../../router/biophotonRoutes';
import { navigationData } from '../../data/navigation';

const pagesDir = path.resolve(import.meta.dirname, '..', '..', 'pages', 'biophoton');

const allItems = navigationSections.flatMap((section) => section.items.map((item) => ({ section, item })));
const nonEmpty = (v: unknown): boolean => typeof v === 'string' && v.trim().length > 0;

// Feature: ssasr-unified-site, BioPhoton navigation data is well-formed
describe('navigation data integrity', () => {
  // 54 since content-gaps: task 5.2 added Researchers > Find a Researcher, task 7.3 Research > Future Research Directions (52 before).
  it('has 13 sections and 54 sub-pages', () => {
    expect(navigationSections).toHaveLength(13);
    expect(allItems).toHaveLength(54);
  });

  it('every path is under the /biophoton prefix (except Home)', () => {
    for (const section of navigationSections.filter((s) => s.items.length > 0)) {
      expect(section.path.startsWith(`${BIOPHOTON_BASE}/`)).toBe(true);
    }
  });

  it('every section has non-empty id, label, path', () => {
    fc.assert(
      fc.property(fc.constantFrom(...navigationSections), (section) => {
        expect(nonEmpty(section.id)).toBe(true);
        expect(nonEmpty(section.label)).toBe(true);
        expect(nonEmpty(section.path)).toBe(true);
      }),
      { numRuns: 50 },
    );
  });

  it('every item has non-empty id, label, path and nests under its section path', () => {
    fc.assert(
      fc.property(fc.constantFrom(...allItems), ({ section, item }) => {
        expect(nonEmpty(item.id)).toBe(true);
        expect(nonEmpty(item.label)).toBe(true);
        expect(nonEmpty(item.path)).toBe(true);
        expect(item.path.startsWith(section.path)).toBe(true);
      }),
      { numRuns: 50 },
    );
  });

  it('ids and paths are unique across the whole structure', () => {
    const ids = [...navigationSections.map((s) => s.id), ...allItems.map(({ item }) => item.id)];
    expect(new Set(ids).size).toBe(ids.length);
    const paths = [...navigationSections.map((s) => s.path), ...allItems.map(({ item }) => item.path)];
    expect(new Set(paths).size).toBe(paths.length);
  });
});

// Feature: ssasr-unified-site, every nav item resolves to a routed page
describe('route coverage', () => {
  it('every item component has a page file and a registered module', () => {
    fc.assert(
      fc.property(fc.constantFrom(...allItems), ({ item }) => {
        expect(fs.existsSync(path.join(pagesDir, `${item.component}.tsx`))).toBe(true);
        expect(findBiophotonPage(item.component)).toBeDefined();
      }),
      { numRuns: 50 },
    );
  });

  it('fails loudly when a navigation entry names a missing component', () => {
    const broken = [
      { id: 'x', label: 'X', path: `${BIOPHOTON_BASE}/x`, items: [{ id: 'y', label: 'Y', path: `${BIOPHOTON_BASE}/x/y`, component: 'DoesNotExist' }] },
    ];
    expect(() => createBiophotonRoutes(broken)).toThrow(/DoesNotExist/);
  });

  it('each item is one segment below its section, so its Tab slug is that segment', () => {
    for (const section of navigationSections.filter((s) => s.items.length > 0)) {
      for (const item of section.items) expect(item.path).toMatch(new RegExp(`^${section.path}/[a-z0-9-]+$`));
    }
  });

  // Updated in place for the layout spec (Requirement 17.1): the menu has two levels. BioPhoton lists its 12 section
  // pages once each; their sub-pages are Tabs, not menu entries.
  it('the merged header navigation lists every BioPhoton section page once, with no third level', () => {
    const biophoton = navigationData.find((i) => i.path === BIOPHOTON_BASE);
    expect(biophoton).toBeDefined();
    const sections = biophoton!.subItems ?? [];
    expect(sections.map((s) => s.path)).toEqual(navigationSections.filter((s) => s.items.length > 0).map((s) => s.path));
    expect(sections.every((s) => (s.subItems ?? []).length === 0)).toBe(true);
    const deeper = navigationData.flatMap((i) => i.subItems ?? []).filter((s) => (s.subItems ?? []).length > 0);
    expect(deeper).toEqual([]);
  });
});
