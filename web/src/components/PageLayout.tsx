import { Component, useEffect, useRef, useState } from 'react';
import type { ErrorInfo, ReactNode } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Container from '@mui/material/Container';
import useMediaQuery from '@mui/material/useMediaQuery';
import type { ContactInfo, NavItem, RelatedSite } from '../data/types';
import { backdropSx, stageSx } from '../layout';
import { HEADER_COLLAPSE_QUERY } from '../theme/theme';
import { findSection } from '../utils/navSection';
import { isPastStickyThreshold } from '../utils/scrollThreshold';
import BackButton, { isFloatingBackPath } from './BackButton';
import BackToTop from './BackToTop';
import LeftNavFrame, { SectionNavDrawer } from './LeftNavFrame';
import PageTransition from './PageTransition';
import SiteFooter from './SiteFooter';
import SiteHeader from './SiteHeader';
import useSiteChrome from '../cms/useSiteChrome';

export interface PageLayoutProps {
  navItems: NavItem[];
  contact: ContactInfo;
  relatedSites: RelatedSite[];
  /** Optional site title shown in the header. */
  title?: string;
}

interface ErrorBoundaryProps {
  children: ReactNode;
  /** Changing this value resets the boundary (e.g. on route change). */
  resetKey?: string;
}

interface ErrorBoundaryState {
  hasError: boolean;
}

class PageErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  componentDidCatch(error: Error, info: ErrorInfo): void {
    console.error('PageLayout: unexpected rendering error', error, info.componentStack);
  }

  componentDidUpdate(prevProps: ErrorBoundaryProps): void {
    if (this.state.hasError && prevProps.resetKey !== this.props.resetKey) {
      this.setState({ hasError: false });
    }
  }

  render(): ReactNode {
    if (this.state.hasError) {
      return (
        <Container maxWidth="lg" sx={{ py: 4 }}>
          <Alert severity="error">
            Something went wrong while displaying this page. Please try another page or reload.
          </Alert>
        </Container>
      );
    }
    return this.props.children;
  }
}

export default function PageLayout({ navItems, contact, relatedSites, title }: PageLayoutProps) {
  const { pathname } = useLocation();
  // the published header and footer; null until it comes, and whenever the backend does not answer (Requirement 15.9)
  const chrome = useSiteChrome();
  const [showBackToTop, setShowBackToTop] = useState(false);
  // The panel is for big screens (wider than the header breakpoint); smaller ones get a drawer. noSsr reads the
  // query on the first render, so phones never flash the panel.
  const collapsed = useMediaQuery(HEADER_COLLAPSE_QUERY, { noSsr: true });
  const section = findSection(navItems, pathname);
  const stageRef = useRef<HTMLDivElement | null>(null);
  const [headerHeight, setHeaderHeight] = useState(0);

  // The left navigation sticks just below the header, whose height changes by breakpoint.
  useEffect(() => {
    const header = stageRef.current?.querySelector<HTMLElement>('header');
    if (!header) return;
    const measure = () => setHeaderHeight(header.offsetHeight);
    measure();
    if (typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(measure);
    observer.observe(header);
    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    const update = () => {
      const hero = document.querySelector<HTMLElement>('[data-hero], .hero');
      const header = document.querySelector<HTMLElement>('header');
      const threshold = hero ? hero.offsetHeight : (header?.offsetHeight ?? 0);
      setShowBackToTop(isPastStickyThreshold(window.scrollY, threshold));
    };
    update();
    window.addEventListener('scroll', update, { passive: true });
    return () => window.removeEventListener('scroll', update);
  }, [pathname]);

  const handleBackToTop = () => {
    const reduceMotion =
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    window.scrollTo({ top: 0, behavior: reduceMotion ? 'auto' : 'smooth' });
  };

  return (
    <Box sx={backdropSx}>
      <Box data-stage ref={stageRef} sx={stageSx}>
        <SiteHeader navItems={navItems} currentPath={pathname} title={title} chrome={chrome?.header} />
        {/* Body row: the left navigation of the header item (big screens; a drawer on small ones) beside the page content. */}
        <Box data-layout-body sx={{ display: 'flex', alignItems: 'flex-start', flexGrow: 1, width: '100%' }}>
          {section && !collapsed && (
            <LeftNavFrame key={section.path} section={section} currentPath={pathname} stickyTop={headerHeight} />
          )}
          <Box
            component="main"
            sx={{ flex: 1, minWidth: 0, alignSelf: 'stretch', boxSizing: 'border-box', position: 'relative' }}
          >
            {section && collapsed && <SectionNavDrawer key={section.path} section={section} currentPath={pathname} />}
            {isFloatingBackPath(pathname) && <BackButton placement="floating" />}
            <PageErrorBoundary resetKey={pathname}>
              <PageTransition>
                <Outlet />
              </PageTransition>
            </PageErrorBoundary>
          </Box>
        </Box>
        <SiteFooter contact={contact} relatedSites={relatedSites} chrome={chrome?.footer} sx={{ mt: 'auto' }} />
        <Box
          sx={{
            position: 'sticky',
            bottom: 0,
            height: 0,
            display: 'flex',
            justifyContent: 'flex-end',
            pr: 2.5,
          }}
        >
          <BackToTop visible={showBackToTop} onActivate={handleBackToTop} />
        </Box>
      </Box>
    </Box>
  );
}
