import Box from '@mui/material/Box';
import CircularProgress from '@mui/material/CircularProgress';
import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from './AuthProvider';
import ChangePasswordPage from './ChangePasswordPage';

/** The admin screens: a signed-in user, who has changed a temporary password; `adminOnly` also needs the ADMIN role. */
export default function ProtectedRoute({ adminOnly = false }: { adminOnly?: boolean }) {
  const { session, isAdmin } = useAuth();
  const location = useLocation();
  if (session.status === 'unknown') {
    return (
      <Box sx={{ display: 'flex', justifyContent: 'center', p: 8 }} aria-busy="true">
        <CircularProgress aria-label="Loading" />
      </Box>
    );
  }
  if (session.status === 'signedOut') {
    return <Navigate to="/admin/login" replace state={{ from: location.pathname + location.search }} />;
  }
  if (session.mustChangePassword) return <ChangePasswordPage />;
  if (adminOnly && !isAdmin) return <Navigate to="/admin" replace />;
  return <Outlet />;
}