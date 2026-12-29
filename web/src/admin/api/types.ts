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
  heading: string | null;
  body: RichNode;
  visible: boolean;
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

export interface Media {
  id: number;
  contentType: string;
  sizeBytes: number;
  width: number | null;
  height: number | null;
  originalName: string | null;
  altText: string | null;
  caption: string | null;
  credit: string | null;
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