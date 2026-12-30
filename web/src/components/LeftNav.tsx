import type { KeyboardEvent, ReactNode } from 'react';
import { Link as RouterLink } from 'react-router-dom';
import Box from '@mui/material/Box';
import Link from '@mui/material/Link';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import ListItemButton from '@mui/material/ListItemButton';
import ListItemText from '@mui/material/ListItemText';
import type { NavItem } from '../data/types';
import { mergeSx } from '../layout/sx';
import { LEFT_NAV } from '../layout/tokens';
import type { WithSx } from '../layout/types';

export interface LeftNavProps extends WithSx {
  /** The current header item (a top-level item with child pages), e.g. Research or BioPhoton. */
  section: NavItem;
  currentPath: string;
  /** Distance from the top of the window where the panel sticks: the header height, in px. */
  stickyTop?: number;
  /** Shown at the end of the heading row, for example the button that hides the panel (Requirement 16.1). */
  toolbar?: ReactNode;
  /** Id of the list of entries, for the `aria-controls` of the button that hides it. */
  listId?: string;
  /** Called when an entry or the heading is followed, so a drawer can close (Requirement 16.4). */
  onNavigate?: () => void;
}

/** The entry is the current page, or a page below it such as a researcher profile under Researchers. */
function isCurrentEntry(item: NavItem, path: string): 'page' | 'true' | undefined {
  if (item.path === path) return 'page';
  return item.path !== '/' && path.startsWith(`${item.path}/`) ? 'true' : undefined;
}

/**
 * Left navigation for the pages of the current header item, after the Template's sidebar
 * (`base-v1.0.0/src/layouts/main-layout/sidebar`). It is one flat list: navigation is two levels deep and the parts of
 * a page are its Tabs (Requirement 17.4). Styles come from the scoped `MuiListItemButton` and `MuiListItemText` theme
 * entries (`[data-left-nav]`).
 */
export default function LeftNav({ section, currentPath, stickyTop = 0, toolbar, listId, onNavigate, sx }: LeftNavProps) {
  /**
   * Keyboard (content-gaps Req 15.1, layout spec Requirement 16.5): Up/Down move between entries, Home/End go to the
   * first and last. Tab keeps the normal order.
   */
  const onKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    if (e.altKey || e.ctrlKey || e.metaKey || e.shiftKey) return;
    const items = Array.from(e.currentTarget.querySelectorAll<HTMLElement>('a[href]'));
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
      default:
        return;
    }
    e.preventDefault();
    next?.focus();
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
      <Box sx={{ display: 'flex', alignItems: 'flex-start', pb: 1, pr: toolbar ? 1 : 0 }}>
        <Link
          component={RouterLink}
          to={section.path}
          underline="hover"
          aria-current={headingCurrent ? 'page' : undefined}
          onClick={onNavigate}
          sx={{
            display: 'block',
            flex: 1,
            minWidth: 0,
            px: 2.5,
            // Same left inset as the items (20px padding after their 3px indicator).
            pl: '23px',
            color: headingCurrent ? 'primary.dark' : 'text.primary',
            fontWeight: 700,
            fontSize: (t) => t.typography.h6.fontSize,
          }}
        >
          {section.label}
        </Link>
        {toolbar}
      </Box>
      <List id={listId} disablePadding>
        {(section.subItems ?? []).map((item) => {
          const current = isCurrentEntry(item, currentPath);
          return (
            <ListItem key={`${item.path}|${item.label}`} disablePadding>
              <ListItemButton component={RouterLink} to={item.path} selected={current !== undefined} aria-current={current} onClick={onNavigate}>
                <ListItemText primary={item.label} />
              </ListItemButton>
            </ListItem>
          );
        })}
      </List>
    </Box>
  );
}
