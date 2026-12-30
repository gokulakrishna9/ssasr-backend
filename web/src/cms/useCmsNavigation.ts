import { useEffect, useState } from 'react';
import { navigationData } from '../data/navigation';
import type { NavItem } from '../data/types';
import { cmsEnabled } from './api/client';
import { getNavigation, peekNavigation } from './api/pages';
import type { CmsNavNode } from './api/pages';

/**
 * Maps the API menu to the shape `SiteHeader` and `LeftNav` already use, so they need no change. A LINK goes to its
 * target. A top-level item whose sub-pages all lie below its own path (BioPhoton) is current for every path below it.
 * The menu has two levels (Requirement 17.1): deeper entries, from a backend that has not converted them to Tabs yet,
 * are left out.
 */
export function mapNavigation(nodes: CmsNavNode[], depth = 0): NavItem[] {
  return nodes.map((node) => {
    const item: NavItem = { label: node.label, path: node.kind === 'LINK' && node.linkTarget ? node.linkTarget : node.path };
    if (depth === 0 && node.children.length > 0) {
      item.subItems = mapNavigation(node.children, depth + 1);
      if (depth === 0 && node.path !== '/' && node.children.every((c) => c.path.startsWith(`${node.path}/`))) {
        item.activePrefix = node.path;
      }
    }
    return item;
  });
}

function initial(): NavItem[] {
  const known = cmsEnabled() ? peekNavigation() : null;
  return known && known.length > 0 ? mapNavigation(known) : navigationData;
}

/**
 * The site menu: from the CMS when it answers, the built-in `navigationData` before that and whenever it does not
 * (no backend, a timeout, an error, an empty menu). Fetched once per session.
 */
export default function useCmsNavigation(): NavItem[] {
  const [items, setItems] = useState<NavItem[]>(initial);
  useEffect(() => {
    if (!cmsEnabled()) return;
    let cancelled = false;
    getNavigation().then(
      (tree) => {
        if (!cancelled && tree.length > 0) setItems(mapNavigation(tree));
      },
      () => {
        /* keep the built-in menu */
      },
    );
    return () => {
      cancelled = true;
    };
  }, []);
  return items;
}