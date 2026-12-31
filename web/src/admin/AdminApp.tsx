import { useState } from 'react';
import CssBaseline from '@mui/material/CssBaseline';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Navigate, Route, Routes } from 'react-router-dom';
import AuthProvider from './auth/AuthProvider';
import LoginPage from './auth/LoginPage';
import ProtectedRoute from './auth/ProtectedRoute';
import AdminLayout, { useAdminDocument } from './layout/AdminLayout';
import SiteChromeScreen from './chrome/SiteChromeScreen';
import MediaScreen from './media/MediaScreen';
import PageEditorScreen from './pages/PageEditorScreen';
import PagesListScreen from './pages/PagesListScreen';
import UsersScreen from './users/UsersScreen';

/** A query client for one admin session. Errors are shown by the screens; a 4xx is not retried. */
export function createAdminQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: (count, error) => count < 2 && (error as { status?: number }).status === 0,
        refetchOnWindowFocus: false,
        staleTime: 5_000,
      },
      mutations: { retry: false },
    },
  });
}

/**
 * The admin area under /admin (Requirement 9). Loaded on demand (React.lazy in routes.tsx), so the public pages do not
 * download the editor. It has its own layout, no public header or footer, and is not in the public menu.
 */
export default function AdminApp() {
  const [queryClient] = useState(createAdminQueryClient);
  useAdminDocument();
  return (
    <QueryClientProvider client={queryClient}>
      <CssBaseline />
      <AuthProvider>
        <Routes>
          <Route path="login" element={<LoginPage />} />
          <Route element={<ProtectedRoute />}>
            <Route element={<AdminLayout />}>
              <Route index element={<PagesListScreen />} />
              <Route path="pages/:id" element={<PageEditorScreen />} />
              <Route path="media" element={<MediaScreen />} />
              <Route path="site-chrome" element={<SiteChromeScreen />} />
              <Route element={<ProtectedRoute adminOnly />}>
                <Route path="users" element={<UsersScreen />} />
              </Route>
            </Route>
          </Route>
          <Route path="*" element={<Navigate to="/admin" replace />} />
        </Routes>
      </AuthProvider>
    </QueryClientProvider>
  );
}