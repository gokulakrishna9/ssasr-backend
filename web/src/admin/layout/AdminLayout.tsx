import { useEffect } from 'react';
import AppBar from '@mui/material/AppBar';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Container from '@mui/material/Container';
import Toolbar from '@mui/material/Toolbar';
import Typography from '@mui/material/Typography';
import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/AuthProvider';

/** Keeps the admin area out of search engines (Requirement 9.1) and names the browser tab. */
export function useAdminDocument(): void {
  useEffect(() => {
    const meta = document.createElement('meta');
    meta.name = 'robots';
    meta.content = 'noindex, nofollow';
    meta.dataset.admin = '';
    document.head.appendChild(meta);
    const title = document.title;
    document.title = 'Content management | SSASR';
    return () => {
      meta.remove();
      document.title = title;
    };
  }, []);
}

const navSx = { color: 'inherit', '&.active': { bgcolor: 'rgba(255,255,255,0.16)' } } as const;

export default function AdminLayout() {
  const { session, isAdmin, logout } = useAuth();
  return (
    <Box sx={{ minHeight: '100vh', bgcolor: 'grey.50' }}>
      <a href="#admin-main" className="admin-skip-link" style={{ position: 'absolute', left: -9999 }} onFocus={(e) => (e.currentTarget.style.left = '8px')} onBlur={(e) => (e.currentTarget.style.left = '-9999px')}>
        Skip to content
      </a>
      <AppBar position="sticky" elevation={1}>
        <Toolbar sx={{ gap: 1, flexWrap: 'wrap' }}>
          <Typography variant="h6" component="p" sx={{ mr: 2, color: 'inherit' }}>
            SSASR CMS
          </Typography>
          <Box component="nav" aria-label="Admin" sx={{ display: 'flex', gap: 1, flexGrow: 1 }}>
            <Button component={NavLink} to="/admin" end sx={navSx}>
              Pages
            </Button>
            <Button component={NavLink} to="/admin/media" sx={navSx}>
              Media
            </Button>
            <Button component={NavLink} to="/admin/site-chrome" sx={navSx}>
              Header and footer
            </Button>
            {isAdmin && (
              <Button component={NavLink} to="/admin/users" sx={navSx}>
                Users
              </Button>
            )}
          </Box>
          <Typography variant="body2" sx={{ color: 'inherit' }}>
            {session.user?.displayName} ({session.user?.role === 'ADMIN' ? 'Admin' : 'Editor'})
          </Typography>
          <Button color="inherit" component="a" href="/" target="_blank" rel="noopener">
            View site
          </Button>
          <Button color="inherit" onClick={() => void logout()}>
            Sign out
          </Button>
        </Toolbar>
      </AppBar>
      <Container component="main" id="admin-main" maxWidth="xl" sx={{ py: 3 }} tabIndex={-1}>
        <Outlet />
      </Container>
    </Box>
  );
}