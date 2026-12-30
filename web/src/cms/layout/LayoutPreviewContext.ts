import { createContext, useContext } from 'react';
import type { Breakpoint } from './types';

/**
 * The screen size the admin preview shows (phone, tablet, desktop). MUI breakpoints follow the browser window, not a
 * box, so the preview tells the grid and the tab bar which size to draw instead. Null on the website.
 */
const LayoutPreviewContext = createContext<Breakpoint | null>(null);

export const LayoutPreviewProvider = LayoutPreviewContext.Provider;

export function usePreviewBreakpoint(): Breakpoint | null {
  return useContext(LayoutPreviewContext);
}
