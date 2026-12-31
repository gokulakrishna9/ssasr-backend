import type { SectionLayout, TabStyle } from '../../cms/layout/types';
import type { RichNode } from '../../cms/api/pages';
import { api, uploadWithProgress } from './http';
import type { ChromeContent, SiteChromeDraft } from '../chrome/model';
import type {
  MediaKind, LoginResponse, Media, PageChange, PageDetail, PageKind, PageResult, PageState, PageView, Placement, Role, SectionChange,
  SectionView, Site, TabView, User, UserChange,
} from './types';

const json = (method: string, body?: unknown) => ({ method, body });
const query = (params: Record<string, string | number | boolean | null | undefined>) => {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== null && v !== '') q.set(k, String(v));
  const s = q.toString();
  return s ? `?${s}` : '';
};

// ---- auth ----
export const login = (email: string, password: string) =>
  api<LoginResponse>('/auth/login', { ...json('POST', { email, password }), anonymous: true });
export const logout = () => api<void>('/auth/logout', { method: 'POST', anonymous: true });
export const changePassword = (currentPassword: string, newPassword: string) =>
  api<LoginResponse>('/auth/change-password', json('POST', { currentPassword, newPassword }));

// ---- pages ----
export interface PageFilter {
  site?: Site | '';
  state?: PageState | '';
  kind?: PageKind | '';
  q?: string;
  sort?: 'path' | 'title' | 'updatedAt';
  order?: 'asc' | 'desc';
  page?: number;
  size?: number;
}
export const listPages = (f: PageFilter) => api<PageResult<PageView>>(`/admin/pages${query({ ...f })}`);
export const getPage = (id: number) => api<PageDetail>(`/admin/pages/${id}`);

export interface NewPage {
  site: Site;
  kind: PageKind;
  path?: string;
  linkTarget?: string;
  parentId?: number | null;
  title: string;
  menuLabel?: string;
  showInMenu?: boolean;
  sortOrder?: number;
  metaDescription?: string;
}
export const createPage = (p: NewPage) => api<PageChange>('/admin/pages', json('POST', p));

export interface PageUpdate {
  version: number;
  site: Site;
  path?: string;
  linkTarget?: string | null;
  parentId: number | null;
  title: string;
  menuLabel: string;
  showInMenu: boolean;
  sortOrder: number;
  metaDescription: string | null;
  tabStyle?: TabStyle;
}
export const updatePage = (id: number, p: PageUpdate) => api<PageChange>(`/admin/pages/${id}`, json('PUT', p));

export type StateAction = 'publish' | 'unpublish' | 'archive' | 'restore';
export const changeState = (id: number, action: StateAction, body: { version?: number; acknowledgeClaims?: boolean } = {}) =>
  api<PageChange>(`/admin/pages/${id}/${action}`, json('POST', body));
/** ADMIN only. Refused (409) for the pages whose text sits between code-driven parts (Requirement 14.5). */
export const setBuiltInLayout = (id: number, body: { version: number; enabled: boolean }) =>
  api<PageChange>(`/admin/pages/${id}/built-in-layout`, json('PUT', body));
export const deletePage = (id: number) => api<void>(`/admin/pages/${id}`, { method: 'DELETE' });

// ---- tabs ----
export const createTab = (pageId: number, t: { title: string; slug?: string; visible?: boolean; hasCodeContent?: boolean }) =>
  api<TabView>(`/admin/pages/${pageId}/tabs`, json('POST', t));
export const updateTab = (id: number, t: { version: number; title: string; slug: string; visible: boolean; hasCodeContent: boolean; pageTitle?: string }) =>
  api<TabView>(`/admin/tabs/${id}`, json('PUT', t));
/** Whether a tab made from a former sub-page shows its built-in page (Requirement 17.10). ADMIN only. */
export const setTabBuiltInLayout = (id: number, body: { version: number; enabled: boolean }) =>
  api<TabView>(`/admin/tabs/${id}/built-in-layout`, json('PUT', body));
export const reorderTabs = (pageId: number, ids: number[]) => api<TabView[]>(`/admin/pages/${pageId}/tabs/order`, json('PUT', { ids }));
export const deleteTab = (id: number) => api<void>(`/admin/tabs/${id}`, { method: 'DELETE' });

// ---- sections ----
/** A text section sends `body`; a component section sends `component` (layout spec, Requirement 11). */
export const createSection = (tabId: number, s: { placement: Placement; heading?: string | null; body?: RichNode; component?: { type: string; config: unknown }; visible?: boolean; layout?: SectionLayout }) =>
  api<SectionChange>(`/admin/tabs/${tabId}/sections`, json('POST', s));
export const updateSection = (id: number, s: { version: number; placement: Placement; heading: string | null; body?: RichNode; component?: { config: unknown }; visible: boolean; layout?: SectionLayout }) =>
  api<SectionChange>(`/admin/sections/${id}`, json('PUT', s));
export const reorderSections = (tabId: number, placement: Placement, ids: number[]) =>
  api<SectionView[]>(`/admin/tabs/${tabId}/sections/order`, json('PUT', { placement, ids }));
export const deleteSection = (id: number) => api<void>(`/admin/sections/${id}`, { method: 'DELETE' });

// ---- media ----
export const listMedia = (f: { cleared?: boolean | null; kind?: MediaKind | null; q?: string; page?: number; size?: number }) =>
  api<PageResult<Media>>(`/admin/media${query({ ...f })}`);
export const getMedia = (id: number) => api<Media>(`/admin/media/${id}`);
export const uploadMedia = (file: File) => {
  const form = new FormData();
  form.append('file', file, file.name);
  return api<Media>('/admin/media', { method: 'POST', form });
};
export const updateMedia = (id: number, m: { version: number; altText: string; caption: string; credit: string; copyrightNote: string; title?: string; description?: string; posterMediaId?: number | null }) =>
  api<Media>(`/admin/media/${id}`, json('PUT', m));
/** A video (MP4, WebM) or PDF document, streamed with progress (layout spec, Requirements 12.1 and 13). */
export const uploadMediaFile = (file: File, onProgress: (fraction: number) => void) =>
  uploadWithProgress<Media>(`/admin/media/files?name=${encodeURIComponent(file.name)}`, file, onProgress);
/** The key built-in pages find a file by (Requirement 12.8). ADMIN only; null removes it. */
export const setMediaKey = (id: number, k: { version: number; key: string | null }) => api<Media>(`/admin/media/${id}/key`, json('PUT', k));
export const setCopyright = (id: number, c: { version: number; cleared: boolean; note: string }) =>
  api<Media>(`/admin/media/${id}/copyright`, json('PUT', c));
export const deleteMedia = (id: number) => api<void>(`/admin/media/${id}`, { method: 'DELETE' });

// ---- users ----
export const listUsers = (page: number, size: number) => api<PageResult<User>>(`/admin/users${query({ page, size })}`);
export const createUser = (u: { email: string; displayName: string; role: Role }) => api<UserChange>('/admin/users', json('POST', u));
export const updateUser = (id: number, u: { displayName?: string; role?: Role; active?: boolean; resetPassword?: boolean }) =>
  api<UserChange>(`/admin/users/${id}`, json('PATCH', u));

/** Every page, for the parent select (the API pages by at most 100). */
export async function allPages(): Promise<PageView[]> {
  const out: PageView[] = [];
  for (let page = 0; ; page++) {
    const result = await listPages({ sort: 'path', order: 'asc', page, size: 100 });
    out.push(...result.items);
    if (out.length >= result.totalElements || result.items.length === 0) return out;
  }
}

// ---- header and footer (layout spec, Requirement 15) ----
export const getSiteChromeDraft = () => api<SiteChromeDraft>('/admin/site-chrome');
export const saveSiteChrome = (version: number, content: ChromeContent) =>
  api<SiteChromeDraft>('/admin/site-chrome', json('PUT', { version, content }));
export const publishSiteChrome = (version: number, acknowledgeClaims: boolean) =>
  api<SiteChromeDraft>('/admin/site-chrome/publish', json('POST', { version, acknowledgeClaims }));