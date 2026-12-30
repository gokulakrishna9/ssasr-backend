import { useEffect, useRef, useState } from 'react';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Drawer from '@mui/material/Drawer';
import IconButton from '@mui/material/IconButton';
import { useTheme } from '@mui/material/styles';
import ChevronLeftIcon from '@mui/icons-material/ChevronLeft';
import ChevronRightIcon from '@mui/icons-material/ChevronRight';
import MenuIcon from '@mui/icons-material/Menu';
import type { NavItem } from '../data/types';
import { LEFT_NAV } from '../layout/tokens';
import useStoredState from '../utils/useStoredState';
import { useReducedMotion } from '../utils/useReducedMotion';
import LeftNav from './LeftNav';

/** The browser keeps the visitor's choice under this key (Requirement 16.3). */
export const LEFT_NAV_STORAGE_KEY = 'ssasr.leftnav.collapsed';
const LIST_ID = 'left-nav-list';
const DRAWER_ID = 'section-nav-drawer';

export interface LeftNavFrameProps {
  section: NavItem;
  currentPath: string;
  /** The header height in px, where the panel and the button to open it stick. */
  stickyTop?: number;
}

/**
 * The left navigation on big screens (layout spec, Requirement 16.1 to 16.3, 16.6). Open, it has its usual width and a
 * "Hide section navigation" button on its heading row. Hidden, it takes no width and its list is not rendered, so it
 * is out of the tab order; a small button at the left edge of the content opens it again. The choice is kept in the
 * browser; a first visit starts open. The width changes with a transition, switched off for reduced motion.
 */
export default function LeftNavFrame({ section, currentPath, stickyTop = 0 }: LeftNavFrameProps) {
  const theme = useTheme();
  const reduceMotion = useReducedMotion();
  const [hidden, setHidden] = useStoredState(LEFT_NAV_STORAGE_KEY, false);
  const hideRef = useRef<HTMLButtonElement | null>(null);
  const showRef = useRef<HTMLButtonElement | null>(null);
  // After a click, focus goes to the button that undoes it, so a keyboard user does not lose their place.
  const focusNext = useRef<'hide' | 'show' | null>(null);

  useEffect(() => {
    if (focusNext.current === 'show') showRef.current?.focus();
    if (focusNext.current === 'hide') hideRef.current?.focus();
    focusNext.current = null;
  }, [hidden]);

  const hide = () => {
    focusNext.current = 'show';
    setHidden(true);
  };
  const show = () => {
    focusNext.current = 'hide';
    setHidden(false);
  };

  return (
    <>
      <Box
        data-left-nav-frame=""
        data-collapsed={hidden ? 'true' : 'false'}
        sx={{
          flex: '0 0 auto',
          width: hidden ? 0 : LEFT_NAV.width,
          alignSelf: 'stretch',
          // clip, not hidden: hidden would make the frame a scroll container and stop the panel from sticking.
          overflow: 'clip',
          transition: reduceMotion ? 'none' : theme.transitions.create('width', { duration: theme.transitions.duration.shorter }),
        }}
      >
        {!hidden && (
          <LeftNav
            section={section}
            currentPath={currentPath}
            stickyTop={stickyTop}
            listId={LIST_ID}
            toolbar={
              <IconButton
                ref={hideRef}
                size="small"
                aria-label="Hide section navigation"
                aria-expanded="true"
                aria-controls={LIST_ID}
                onClick={hide}
                sx={{ color: 'text.secondary', mt: '-2px' }}
              >
                <ChevronLeftIcon fontSize="small" />
              </IconButton>
            }
          />
        )}
      </Box>
      {hidden && (
        // No width of its own: the content takes the whole row and the button sits over its left edge.
        <Box sx={{ position: 'sticky', top: stickyTop + 8, alignSelf: 'flex-start', width: 0, zIndex: 3 }}>
          <Button
            ref={showRef}
            aria-label="Show section navigation"
            aria-expanded="false"
            onClick={show}
            title="Show section navigation"
            sx={{
              minWidth: 0,
              px: 0.25,
              py: 1,
              bgcolor: 'background.paper',
              color: 'text.secondary',
              border: 1,
              borderLeft: 0,
              borderColor: 'divider',
              borderRadius: '0 8px 8px 0',
              boxShadow: 1,
              '&:hover': { bgcolor: 'background.paper', color: 'text.primary' },
            }}
          >
            <ChevronRightIcon fontSize="small" />
          </Button>
        </Box>
      )}
    </>
  );
}

/**
 * The left navigation on small screens (Requirement 16.4): closed by default, a "Section navigation" button above the
 * page title opens it as a panel from the left. It closes when the visitor picks a page, presses Escape or taps
 * outside it, and focus then returns to the button (MUI's Modal restores it and keeps focus inside while open).
 */
export function SectionNavDrawer({ section, currentPath }: { section: NavItem; currentPath: string }) {
  const theme = useTheme();
  const reduceMotion = useReducedMotion();
  const [open, setOpen] = useState(false);
  const close = () => setOpen(false);
  return (
    <Box data-section-nav-button="" sx={{ px: 2, pt: 1.5 }}>
      <Button
        variant="outlined"
        size="small"
        startIcon={<MenuIcon fontSize="small" />}
        aria-expanded={open}
        aria-controls={open ? DRAWER_ID : undefined}
        onClick={() => setOpen(true)}
      >
        Section navigation
      </Button>
      <Drawer
        anchor="left"
        open={open}
        onClose={close}
        transitionDuration={
          reduceMotion ? 0 : { enter: theme.transitions.duration.enteringScreen, exit: theme.transitions.duration.leavingScreen }
        }
        PaperProps={{ id: DRAWER_ID }}
      >
        <LeftNav
          section={section}
          currentPath={currentPath}
          onNavigate={close}
          sx={{ position: 'static', maxHeight: 'none', borderRight: 0, minHeight: '100%' }}
        />
      </Drawer>
    </Box>
  );
}
