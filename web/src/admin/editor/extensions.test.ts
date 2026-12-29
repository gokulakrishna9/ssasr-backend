import { Editor } from '@tiptap/core';
import { afterEach, describe, expect, it } from 'vitest';
import { extensions, isAllowedHref } from './extensions';

// The allow-list of the backend (RichTextSchema, Requirement 7.2) and the editor's own top node and text.
const ALLOWED_NODES = ['doc', 'text', 'paragraph', 'heading', 'bulletList', 'orderedList', 'listItem', 'blockquote', 'horizontalRule', 'hardBreak', 'table', 'tableRow', 'tableHeader', 'tableCell', 'image'];
const ALLOWED_MARKS = ['bold', 'italic', 'underline', 'link'];

let editor: Editor | null = null;
afterEach(() => {
  editor?.destroy();
  editor = null;
});
const make = (content: unknown = '<p></p>') => (editor = new Editor({ extensions, content: content as never }));

describe('the editor schema', () => {
  it('has exactly the nodes and marks the backend accepts', () => {
    const e = make();
    expect(Object.keys(e.schema.nodes).sort()).toEqual([...ALLOWED_NODES].sort());
    expect(Object.keys(e.schema.marks).sort()).toEqual([...ALLOWED_MARKS].sort());
  });

  it('offers headings 3 and 4 only', () => {
    const e = make('<h1>One</h1><h2>Two</h2><h3>Three</h3><h4>Four</h4>');
    const levels = (e.getJSON().content ?? []).map((n) => (n.type === 'heading' ? n.attrs?.level : n.type));
    expect(levels).toEqual(['paragraph', 'paragraph', 3, 4]);
  });

  it('writes an image as a mediaId only, and refuses a pasted image with a free address', () => {
    const e = make('<p>a</p>');
    e.commands.insertContent({ type: 'image', attrs: { mediaId: 7, src: 'https://evil.test/x.png', alt: 'x' } });
    const json = JSON.stringify(e.getJSON());
    expect(json).toContain('{"type":"image","attrs":{"mediaId":7}}');
    expect(json).not.toContain('evil.test');
    const pasted = make('<p><img src="https://evil.test/x.png"></p>');
    expect(JSON.stringify(pasted.getJSON())).not.toContain('image');
    const fromLibrary = make('<p><img data-media-id="12" src="/whatever"></p>');
    expect(JSON.stringify(fromLibrary.getJSON())).toContain('"mediaId":12');
  });

  it('keeps only href and title on a link, and refuses addresses the backend refuses', () => {
    const e = make('<p><a href="https://doi.org/1" target="_blank" rel="x" class="y">ok</a> <a href="javascript:alert(1)">bad</a></p>');
    const marks = (e.getJSON().content?.[0].content ?? []).flatMap((n) => n.marks ?? []);
    expect(marks).toEqual([{ type: 'link', attrs: { href: 'https://doi.org/1', title: null } }]);
  });

  it('drops code, strike and other formatting that the backend refuses', () => {
    const e = make('<p><code>c</code> <s>s</s> <mark>m</mark></p><pre><code>block</code></pre>');
    const json = JSON.stringify(e.getJSON());
    for (const t of ['code', 'codeBlock', 'strike', 'highlight']) expect(json).not.toContain(`"type":"${t}"`);
  });
});

describe('isAllowedHref', () => {
  it('accepts http(s), mailto, tel and paths from /', () => {
    for (const ok of ['https://doi.org/10.1', 'http://example.org', 'mailto:info@ssasr.org', 'tel:+911234', '/biophoton/about']) expect(isAllowedHref(ok), ok).toBe(true);
  });
  it('refuses the rest', () => {
    for (const bad of ['javascript:alert(1)', 'data:text/html,x', '//evil.test', '/\\evil', 'ftp://x', 'https://', 'mailto:', 'x y', 'about:blank', '']) expect(isAllowedHref(bad), bad).toBe(false);
  });
});