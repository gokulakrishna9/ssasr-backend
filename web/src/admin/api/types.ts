import type { SectionLayout, TabStyle } from '../../cms/layout/types';
/** The shapes of the admin API (backend design, "Admin API"). Times are ISO-8601 instants. */
import type { RichNode } from '../../cms/api/pages';

export type Role = 'ADMIN' | 'EDITOR';
export type Site = 'MAIN' | 'BIOPHOTON';
export type PageKind = 'CONTENT' | 'GROUP' | 'LINK';
export type PageState = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';
export type Placement = 'TOP' | 'BOTTOM';

export interface UserSummary {
  id: number;
  email: string;
  displayName: string;
  role: Role;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  /** Seconds. */
  expiresIn: number;
  mustChangePassword: boolean;
  user: UserSummary;
}

export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
}

export interface ClaimWarning {
  term: string;
  field: 'title' | 'heading' | 'body';
  sectionId: number | null;
}

export interface PageView {
  id: number;
  site: Site;
  path: string;
  kind: PageKind;
  linkTarget: string | null;
  parentId: number | null;
  title: string;
  menuLabel: string;
  showInMenu: boolean;
  sortOrder: number;
  metaDescription: string | null;
  state: PageState;
  /** The look of the tab bar (layout spec, Requirement 8.3). */
  tabStyle: TabStyle;
  /** The page shows its built-in layout and text instead of its sections (Requirement 14). */
  builtInLayout: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
  updatedBy: number | null;
}

export interface SectionView {
  id: number;
  tabId: number;
  placement: Placement;
  sortOrder: number;
  /** TEXT or COMPONENT (layout spec, Requirement 11); fixed when the section is created. */
  kind?: 'TEXT' | 'COMPONENT';
  heading: string | null;
  /** The rich text of a text section; null for a component section. */
  body: RichNode | null;
  /** The type and stored configuration of a component section; null for text. */
  component?: { type: string; config: unknown } | null;
  visible: boolean;
  layout: SectionLayout;
  version: number;
  updatedAt: string;
}

export interface TabDetailView {
  id: number;
  slug: string;
  title: string;
  sortOrder: number;
  visible: boolean;
  hasCodeContent: boolean;
  /** The title of the sub-page this tab was made from; the browser title while it is selected (Requirement 17.8). */
  pageTitle?: string | null;
  /** The tab shows the built-in page it was made from (Requirement 17.10). */
  builtInLayout?: boolean;
  version: number;
  updatedAt: string;
  sections: SectionView[];
}

export interface TabView extends Omit<TabDetailView, 'sections'> {
  pageId: number;
}

export interface PageDetail {
  page: PageView;
  tabs: TabDetailView[];
  warnings: ClaimWarning[];
}

export interface PageChange {
  page: PageView;
  warnings: ClaimWarning[];
}

export interface SectionChange {
  section: SectionView;
  warnings: ClaimWarning[];
}

/** What a media file is (layout spec, Requirements 12 and 13). */
export type MediaKind = 'IMAGE' | 'VIDEO' | 'DOCUMENT';

export interface Media {
  id: number;
  /** Missing from backends before videos. */
  kind?: MediaKind;
  contentType: string;
  sizeBytes: number;
  width: number | null;
  height: number | null;
  originalName: string | null;
  altText: string | null;
  caption: string | null;
  credit: string | null;
  /** The name of a video or document; needed before a page with it is published. */
  title?: string | null;
  description?: string | null;
  /** An image shown before a video plays. */
  posterMediaId?: number | null;
  /** The key built-in pages find the file by (for example lab-tour). */
  key?: string | null;
  copyrightCleared: boolean;
  copyrightNote: string | null;
  version: number;
  createdAt: string;
  url: string | null;
  adminUrl: string;
}

export interface User {
  id: number;
  email: string;
  displayName: string;
  role: Role;
  active: boolean;
  mustChangePassword: boolean;
  lockedUntil: string | null;
  createdAt: string;
}

export interface UserChange {
  user: User;
  temporaryPassword: string | null;
}