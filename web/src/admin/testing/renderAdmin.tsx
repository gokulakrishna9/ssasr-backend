import { render } from '@testing-library/react';
import { ThemeProvider } from '@mui/material/styles';
import { RouterProvider, createMemoryRouter } from 'react-router-dom';
import { theme } from '../../theme/theme';
import AdminApp from '../AdminApp';
// jsdom-safe Request, so that navigation in a data router works under jsdom (as the routing tests do)
import '../../__tests__/helpers/router';

/** The admin app in a memory data router (useBlocker needs one), at `path`. */
export function renderAdmin(path: string) {
  const router = createMemoryRouter([{ path: '/admin/*', element: <AdminApp /> }, { path: '*', element: <p>Public site</p> }], { initialEntries: [path] });
  const view = render(
    <ThemeProvider theme={theme}>
      <RouterProvider router={router} />
    </ThemeProvider>,
  );
  return { ...view, router };
}