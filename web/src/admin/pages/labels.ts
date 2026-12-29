import type { ChipProps } from '@mui/material/Chip';
import type { PageKind, PageState, Site } from '../api/types';

export const stateLabel: Record<PageState, string> = { DRAFT: 'Draft', PUBLISHED: 'Published', ARCHIVED: 'Archived' };
export const stateColor: Record<PageState, ChipProps['color']> = { DRAFT: 'default', PUBLISHED: 'success', ARCHIVED: 'warning' };
export const kindLabel: Record<PageKind, string> = { CONTENT: 'Page', GROUP: 'Menu group', LINK: 'Menu link' };
export const siteLabel: Record<Site, string> = { MAIN: 'SSASR', BIOPHOTON: 'BioPhoton' };
export const fieldLabel: Record<string, string> = { title: 'the page title', heading: 'a section heading', body: 'a section text' };