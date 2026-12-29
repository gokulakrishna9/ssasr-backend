import type { NavItem } from '../data/types';

/** True when the path is the item's path, any descendant's path, or under the item's activePrefix. */
export function isInItem(item: NavItem, path: string): boolean {
  if (item.path === path) return true;
  const prefix = item.activePrefix;
  if (prefix !== undefined && (path === prefix || path.startsWith(`${prefix}/`))) return true;
  return (item.subItems ?? []).some((sub) => isInItem(sub, path));
}

/**
 * The top-level item with sub-items (a Section) that the path belongs to, or undefined.
 * Items without sub-items are never Sections, so Home, About, and Contact return undefined.
 */
export function findSection(items: NavItem[], path: string): NavItem | undefined {
  return items.find((item) => (item.subItems?.length ?? 0) > 0 && isInItem(item, path));
}
