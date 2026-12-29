import { existsSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import images, { imageCrops } from '../../data/biophoton/images';

/** Content-gaps Req 13: the image catalogue. */

const docsRoot = join(process.cwd(), '..', '..', 'ssasr'); // paid_projects/ssasr (project_docs); the tests run in ssasr-backend/web
const hasDocs = existsSync(join(docsRoot, 'project_docs'));
const stem = (path: string) => (path.split('/').pop() ?? '').replace(/\.[^.]+$/, '');

describe('image catalogue', () => {
  it('has unique ids and sources', () => {
    const ids = images.map((i) => i.id);
    expect(new Set(ids).size).toBe(ids.length);
    const files = images.map((i) => i.sourceFile);
    expect(new Set(files).size).toBe(files.length);
  });

  it('keeps watermarked images uncleared until the owner answers Q8 (Req 13.2)', () => {
    expect(images.filter((i) => i.watermark && i.copyrightCleared !== false).map((i) => i.id)).toEqual([]);
  });

  it('marks AI-generated images and credits every image (Req 13.1, 13.5)', () => {
    for (const i of images) expect(i.credit.trim(), i.id).not.toBe('');
    expect(images.filter((i) => i.aiGenerated).length).toBeGreaterThan(0);
  });

  it('does not use the file name as alt text (Req 13.7)', () => {
    for (const i of images) {
      const fileWords = stem(i.sourceFile).replace(/[_-]+/g, ' ').toLowerCase();
      expect(i.alt.toLowerCase(), i.id).not.toBe(fileWords);
      expect(i.alt.length, i.id).toBeGreaterThan(30);
    }
  });

  it('lists crops only for catalogued files, and every cropped file notes its overlay', () => {
    for (const name of Object.keys(imageCrops)) {
      const entry = images.find((i) => i.sourceFile.endsWith(`/${name}`));
      expect(entry, name).toBeDefined();
      expect(entry?.identificationNote, name).toMatch(/GPS Map Camera/);
    }
  });

  it.skipIf(!hasDocs)('points at source files that exist in project_docs', () => {
    expect(images.filter((i) => !existsSync(join(docsRoot, i.sourceFile))).map((i) => i.sourceFile)).toEqual([]);
  });
});
