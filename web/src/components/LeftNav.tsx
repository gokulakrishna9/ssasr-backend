import { useEffect, useState } from 'react';
import type { KeyboardEvent } from 'react';
import { Link as RouterLink } from 'react-router-dom';
import Box from '@mui/material/Box';
import Collapse from '@mui/material/Collapse';
import IconButton from '@mui/material/IconButton';
import Link from '@mui/material/Link';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import ListItemButton from '@mui/material/ListItemButton';
import ListItemText from '@mui/material/ListItemText';
import ExpandLessIcon from '@mui/icons-material/ExpandLess';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import type { NavItem } from '../data/types';
import { mergeSx } from '../layout/sx';
import { LEFT_NAV } from '../layout/tokens';
import type { WithSx } from '../layout/types';
import { isInItem } from '../utils/navSection';
import { useReducedMotion } from '../utils/useReducedMotion';

export interface LeftNavProps extends WithSx {
  /** The current Section (a top-level item with sub-items), e.g. Research or BioPhoton. */
  section: NavItem;
  currentPath: string;
  /** Distance from the top of the window where the panel sticks: the header height, in px. */
  stickyTop?: number;
}

const isGroup = (item: NavItem) => (item.subItems?.length ?? 0) > 0;
const groupId = (path: string) => `left-nav-group${path.replace(/[^a-z0-9]+/gi, '-')}`;

/** Paths of the Groups that contain the current page. */
function groupsContaining(section: NavItem, path: string): string[] {
  return (section.subItems ?? []).filter((item) => isGroup(item) && isInItem(item, path)).map((item) => item.path);
}

/**
 * Left navigation for the pages of the current Section, after the Template's sidebar
 * (`base-v1.0.0/src/layouts/main-layout/sidebar`). Groups (for example BioPhoton > About) expand in
 * place; the Group holding the current page starts expanded. Styles come from the scoped
 * `MuiListItemButton` and `MuiListItemText` theme entries (`[data-left-nav]`).
 */
export default function LeftNav({ section, currentPath, stickyTop = 0, sx }: LeftNavProps) {
  const reduceMotion = useReducedMotion();
  const [expanded, setExpanded] = useState<Set<string>>(() => new Set(groupsContaining(section, currentPath)));

  // Opening a page expands its Group; Groups the user opened or closed keep their state otherwise.
  useEffect(() => {
    const needed = groupsContaining(section, currentPath);
    setExpanded((prev) => (needed.every((p) => prev.has(p)) ? prev : new Set([...prev, ...needed])));
  }, [section, currentPath]);

  const toggle = (path: string) =>
    setExpanded((prev) => {
      const next = new Set(prev);
      if (next.has(path)) next.delete(path);
      else next.add(path);
      return next;
    });

  /**
   * Keyboard (content-gaps Req 15.1): Up/Down move between visible entries, Home/End go to the first and
   * last, Right/Left expand/collapse a Group (Left on a page inside a Group moves to the Group).
   * Tab keeps the normal order.
   */
  const onKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    if (e.altKey || e.ctrlKey || e.metaKey || e.shiftKey) return;
    const items = Array.from(e.currentTarget.querySelectorAll<HTMLElement>('a[href], button:not([disabled])'));
    const active = document.activeElement as HTMLElement | null;
    const i = active ? items.indexOf(active) : -1;
    if (i < 0) return;
    let next: HTMLElement | undefined;
    switch (e.key) {
      case 'ArrowDown':
        next = items[Math.min(i + 1, items.length - 1)];
        break;
      case 'ArrowUp':
        next = items[Math.max(i - 1, 0)];
        break;
      case 'Home':
        next = items[0];
        break;
      case 'End':
        next = items[items.length - 1];
        break;
      case 'ArrowRight':
      case 'ArrowLeft': {
        const group = active?.dataset.groupPath;
        const parent = active?.dataset.parentGroup;
        if (group) {
          const open = expanded.has(group);
          if (e.key === 'ArrowRight' ? !open : open) toggle(group);
          e.preventDefault();
          return;
        }
        if (parent && e.key === 'ArrowLeft') {
          next = items.find((el) => el.dataset.groupPath === parent && el.tagName === 'A');
          break;
        }
        return;
      }
      default:
        return;
    }
    e.preventDefault();
    next?.focus();
  };
  const renderLeaf = (item: NavItem, nested: boolean, parentPath?: string) => {
    const current = item.path === currentPath;
    return (
      <ListItem key={`${item.path}|${item.label}`} disablePadding>
        <ListItemButton
          component={RouterLink}
          to={item.path}
          selected={current}
          aria-current={current ? 'page' : undefined}
          data-parent-group={parentPath}
          sx={nested ? { pl: 5 } : undefined}
        >
          <ListItemText primary={item.label} />
        </ListItemButton>
      </ListItem>
    );
  };

  const renderGroup = (item: NavItem) => {
    const open = expanded.has(item.path);
    const current = item.path === currentPath;
    const containsCurrent = !current && isInItem(item, currentPath);
    const id = groupId(item.path);
    return (
      <ListItem key={`${item.path}|${item.label}`} disablePadding sx={{ display: 'block' }}>
        <Box sx={{ display: 'flex', alignItems: 'center' }}>
          <ListItemButton
            component={RouterLink}
            to={item.path}
            selected={current}
            aria-current={current ? 'page' : containsCurrent ? 'true' : undefined}
            data-group-path={item.path}
            sx={{ flex: 1, minWidth: 0 }}
          >
            <ListItemText primary={item.label} />
          </ListItemButton>
          <IconButton
            size="small"
            aria-expanded={open}
            aria-controls={id}
            aria-label={`${open ? 'Collapse' : 'Expand'} ${item.label}`}
            onClick={() => toggle(item.path)}
            data-group-path={item.path}
            sx={{ mr: 1, color: 'text.secondary' }}
          >
            {open ? <ExpandLessIcon fontSize="small" /> : <ExpandMoreIcon fontSize="small" />}
          </IconButton>
        </Box>
        {/* unmountOnExit: pages of a collapsed Group are not in the DOM, so Tab skips them. */}
        <Collapse in={open} timeout={reduceMotion ? 0 : 'auto'} unmountOnExit>
          <List id={id} disablePadding>
            {(item.subItems ?? []).map((sub) => renderLeaf(sub, true, item.path))}
          </List>
        </Collapse>
      </ListItem>
    );
  };

  const headingCurrent = section.path === currentPath;

  return (
    <Box
      component="nav"
      aria-label="Section navigation"
      data-left-nav=""
      onKeyDown={onKeyDown}
      sx={mergeSx(
        {
          width: LEFT_NAV.width,
          flexShrink: 0,
          alignSelf: 'flex-start',
          position: 'sticky',
          top: stickyTop,
          maxHeight: `calc(100vh - ${stickyTop}px)`,
          overflowY: 'auto',
          overflowX: 'hidden',
          boxSizing: 'border-box',
          bgcolor: 'background.paper',
          borderRight: 1,
          borderColor: 'divider',
          py: 2,
        },
        sx,
      )}
    >
      <Link
        component={RouterLink}
        to={section.path}
        underline="hover"
        aria-current={headingCurrent ? 'page' : undefined}
        sx={{
          display: 'block',
          px: 2.5,
          pb: 1,
          // Same left inset as the items (20px padding after their 3px indicator).
          pl: '23px',
          color: headingCurrent ? 'primary.dark' : 'text.primary',
          fontWeight: 700,
          fontSize: (t) => t.typography.h6.fontSize,
        }}
      >
        {section.label}
      </Link>
      <List disablePadding>{(section.subItems ?? []).map((item) => (isGroup(item) ? renderGroup(item) : renderLeaf(item, false)))}</List>
    </Box>
  );
}
