import { DEFAULT_LAYOUT } from '../../cms/layout/types';
import type { Media, PageDetail, PageView, SectionView, TabDetailView } from '../api/types';

export const pageView = (over: Partial<PageView> = {}): PageView => ({
  id: 5, site: 'MAIN', path: '/about', kind: 'CONTENT', linkTarget: null, parentId: null, title: 'About SSASR', menuLabel: 'About',
  showInMenu: true, sortOrder: 20, metaDescription: 'About the society', state: 'PUBLISHED', tabStyle: 'STANDARD', builtInLayout: false, version: 3,
  createdAt: '2026-12-28T10:00:00Z', updatedAt: '2026-12-28T10:00:00Z', updatedBy: 1, ...over,
});

const para = (text: string) => ({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text }] }] });

export const sectionView = (id: number, over: Partial<SectionView> = {}): SectionView => ({
  id, tabId: 50, placement: 'TOP', sortOrder: id * 10, heading: `Heading ${id}`, body: para(`Body ${id}`), visible: true, layout: DEFAULT_LAYOUT, version: 2,
  updatedAt: '2026-12-28T10:00:00Z', ...over,
});

export const tabView = (over: Partial<TabDetailView> = {}): TabDetailView => ({
  id: 50, slug: 'main', title: 'Main', sortOrder: 10, visible: true, hasCodeContent: false, version: 0, updatedAt: '2026-12-28T10:00:00Z',
  sections: [sectionView(1), sectionView(2), sectionView(3)], ...over,
});

export const pageDetail = (over: Partial<PageDetail> = {}): PageDetail => ({ page: pageView(), tabs: [tabView()], warnings: [], ...over });

export const media = (id: number, over: Partial<Media> = {}): Media => ({
  id, contentType: 'image/png', sizeBytes: 2048, width: 10, height: 10, originalName: `img-${id}.png`, altText: `Alt ${id}`, caption: null,
  credit: null, copyrightCleared: false, copyrightNote: null, version: 0, createdAt: '2026-12-28T10:00:00Z', url: null,
  adminUrl: `/api/v1/admin/media/${id}/file`, ...over,
});

export const pageList = (items: PageView[]) => ({ items, page: 0, size: 20, totalElements: items.length });