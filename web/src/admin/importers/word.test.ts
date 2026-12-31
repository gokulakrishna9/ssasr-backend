import { describe, expect, it } from 'vitest';
import type { RichNode } from '../../cms/api/pages';
import { wordDocument } from './__fixtures__/samples';
import { WordImportError, appendDoc, convertWord } from './word';

/** Layout spec, Requirements 13.7 to 13.10 and 18.10: Word to rich text. */

const text = (n: RichNode): string => (n.type === 'text' ? (n.text ?? '') : (n.content ?? []).map(text).join(''));
const find = (n: RichNode, pred: (x: RichNode) => boolean): RichNode[] => [...(pred(n) ? [n] : []), ...(n.content ?? []).flatMap((c) => find(c, pred))];
const marks = (doc: RichNode, word: string) => find(doc, (x) => x.type === 'text' && x.text === word)[0]?.marks?.map((m) => m.type) ?? [];

describe('convertWord', () => {
  it('keeps headings at the allowed levels: Title, heading 1 and 2 at level 3, deeper at level 4', async () => {
    const { doc } = await convertWord(await wordDocument());
    const headings = find(doc, (x) => x.type === 'heading').map((h) => [h.attrs?.level, text(h)]);
    expect(headings).toEqual([
      [3, 'Lab report'],
      [3, 'Introduction'],
      [3, 'Details'],
      [4, 'Deeper'],
      [3, 'Results'],
    ]);
  });

  it('keeps bold, italic, underline, lists, tables and allowed links, and drops the rest', async () => {
    const { doc } = await convertWord(await wordDocument());
    expect(marks(doc, 'Bold')).toEqual(['bold']);
    expect(marks(doc, 'italic')).toEqual(['italic']);
    expect(marks(doc, 'underlined')).toEqual(['underline']);
    expect(marks(doc, 'struck')).toEqual([]);
    expect(find(doc, (x) => x.type === 'bulletList' || x.type === 'orderedList')).toHaveLength(1);
    expect(find(doc, (x) => x.type === 'listItem').map(text)).toEqual(['First point', 'Second point']);
    expect(find(doc, (x) => x.type === 'table')).toHaveLength(1);
    const ssasr = find(doc, (x) => x.type === 'text' && x.text === 'SSASR')[0];
    expect(ssasr.marks?.[0]).toMatchObject({ type: 'link', attrs: { href: 'https://ssasr.org/' } });
    // a refused link keeps its words as plain text
    expect(marks(doc, 'a script')).toEqual([]);
    expect(text(doc)).toContain('a script');
    // no footnote text and no images in the text
    expect(text(doc)).not.toContain('A footnote');
    expect(find(doc, (x) => x.type === 'image')).toEqual([]);
  });

  it('lists what was dropped', async () => {
    const { dropped } = await convertWord(await wordDocument());
    expect(dropped).toContain('1 footnote or endnote');
    expect(dropped.some((d) => d.startsWith('1 link whose address is not allowed'))).toBe(true);
    expect(dropped).toContain('Fonts, colours, text boxes, comments, tracked changes and fields');
  });

  it('collects the images instead of placing them', async () => {
    const { images } = await convertWord(await wordDocument());
    expect(images.map((i) => i.contentType)).toEqual(['image/png', 'image/x-emf']);
    expect(images[0].bytes.byteLength).toBeGreaterThan(0);
  });

  it('cuts the document before each heading 1, which becomes the part heading', async () => {
    const { parts } = await convertWord(await wordDocument());
    expect(parts.map((p) => p.heading)).toEqual([null, 'Introduction', 'Results']);
    expect(text(parts[0].doc)).toBe('Lab report');
    expect(text(parts[1].doc)).toContain('First point');
    expect(text(parts[1].doc)).not.toContain('Introduction');
    expect(text(parts[2].doc)).toBe('It worked.');
  });

  it('refuses a file that is not a Word document', async () => {
    await expect(convertWord(new TextEncoder().encode('plain text').buffer as ArrayBuffer)).rejects.toBeInstanceOf(WordImportError);
  });
});

describe('appendDoc', () => {
  const doc = (t: string): RichNode => ({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: t }] }] });

  it('adds the imported text after the existing text, or takes its place in an empty section', () => {
    expect(appendDoc(doc('Old'), doc('New')).content?.map(text)).toEqual(['Old', 'New']);
    expect(appendDoc({ type: 'doc', content: [{ type: 'paragraph' }] }, doc('New'))).toEqual(doc('New'));
  });
});
