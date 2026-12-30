import type { ComponentType } from "react";
import biophotonSections from "../data/biophoton/navigation";
import type { BiophotonSection } from "../data/biophoton/navigation";

type PageModule = { default: ComponentType };

// Every page file under src/pages/biophoton is registered here; a Tab is looked up by the `component` name in the
// navigation data, so adding a data entry adds its Tab.
const pageModules = import.meta.glob<PageModule>("../pages/biophoton/*.tsx", { eager: true });

export function findBiophotonPage(name: string): ComponentType | undefined {
  return pageModules[`../pages/biophoton/${name}.tsx`]?.default;
}

/** One former BioPhoton sub-page, now a Tab of its section page (Requirement 17.5). */
export interface BuiltInTab {
  /** The last segment of the old path, as the backend's conversion makes it. */
  slug: string;
  /** The menu label, which is the Tab title. */
  title: string;
  /** The old address, which redirects to the Tab (Requirement 17.9). */
  legacyPath: string;
  component: string;
}

/** The Tab slug of a former sub-page: the last segment of its path. */
export function tabSlugOf(path: string): string {
  return path.slice(path.lastIndexOf("/") + 1);
}

export function builtInTabsOf(sectionPath: string, sections: BiophotonSection[] = biophotonSections): BuiltInTab[] {
  const section = sections.find((s) => s.path === sectionPath);
  return (section?.items ?? []).map((item) => ({
    slug: tabSlugOf(item.path),
    title: item.label,
    legacyPath: item.path,
    component: item.component,
  }));
}

/** The built-in page component of a section page's Tab, so a CMS Tab with `builtInLayout` shows it (Requirement 17.10). */
export function builtInTabComponent(sectionPath: string, slug: string): ComponentType | undefined {
  const tab = builtInTabsOf(sectionPath).find((t) => t.slug === slug);
  return tab ? findBiophotonPage(tab.component) : undefined;
}
