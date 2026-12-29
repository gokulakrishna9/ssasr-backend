import { describe, expect, it } from 'vitest';
import { findSection, isInItem } from './navSection';
import { navigationData } from '../data/navigation';
import biophotonSections from '../data/biophoton/navigation';

const label = (path: string) => findSection(navigationData, path)?.label;

describe('findSection', () => {
  it.each([
    '/current-research',
    '/research-projects',
    '/research-team',
    '/publications',
    '/biophoton-lab-setup',
    '/plant-electrophysiology',
    '/polyhouse',
  ])('puts %s in Research', (path) => {
    expect(label(path)).toBe('Research');
  });

  it('puts the BioPhoton home page and every BioPhoton sub-page in BioPhoton', () => {
    expect(label('/biophoton')).toBe('BioPhoton');
    for (const section of biophotonSections) {
      for (const item of section.items) expect(label(item.path), item.path).toBe('BioPhoton');
    }
  });

  it.each(['/', '/about', '/members', '/contact', '/gallery', '/no-such-page', '/biophotonics'])(
    'finds no Section for %s',
    (path) => {
      expect(label(path)).toBeUndefined();
    },
  );

  it('ignores items without sub-items even when the path matches', () => {
    expect(findSection([{ label: 'Solo', path: '/solo' }], '/solo')).toBeUndefined();
  });
});

describe('isInItem', () => {
  const tree = {
    label: 'A',
    path: '/a',
    subItems: [{ label: 'B', path: '/b', subItems: [{ label: 'C', path: '/c' }] }],
  };
  it('matches the item, a child, and a grandchild, and nothing else', () => {
    expect(isInItem(tree, '/a')).toBe(true);
    expect(isInItem(tree, '/b')).toBe(true);
    expect(isInItem(tree, '/c')).toBe(true);
    expect(isInItem(tree, '/d')).toBe(false);
  });
});
