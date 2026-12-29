import { render, screen } from '@testing-library/react';
import { ThemeProvider } from '@mui/material/styles';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { theme } from '../../theme/theme';
import type { RichNode } from '../api/pages';
import RichText, { classifyHref, mediaUrl } from './RichText';

const text = (t: string, marks?: RichNode['marks']): RichNode => ({ type: 'text', text: t, ...(marks ? { marks } : {}) });
const p = (...content: RichNode[]): RichNode => ({ type: 'paragraph', content });
const doc = (...content: RichNode[]): RichNode => ({ type: 'doc', content });

function show(document: RichNode | null | undefined) {
  return render(
    <ThemeProvider theme={theme}>
      <MemoryRouter>
        <RichText doc={document} />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

describe('RichText', () => {
  it('renders paragraphs, headings 3 and 4, a rule and a quote', () => {
    const { container } = show(
      doc(
        { type: 'heading', attrs: { level: 3 }, content: [text('Three')] },
        { type: 'heading', attrs: { level: 4 }, content: [text('Four')] },
        p(text('Body')),
        { type: 'horizontalRule' },
        { type: 'blockquote', content: [p(text('Quoted'))] },
      ),
    );
    expect(screen.getByRole('heading', { level: 3, name: 'Three' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Four' })).toBeInTheDocument();
    expect(container.querySelectorAll('p')).toHaveLength(2);
    expect(container.querySelector('hr')).not.toBeNull();
    expect(container.querySelector('blockquote p')?.textContent).toBe('Quoted');
  });

  it('renders bullet and ordered lists, nested, with a start number', () => {
    const { container } = show(
      doc(
        { type: 'bulletList', content: [{ type: 'listItem', content: [p(text('a')), { type: 'orderedList', attrs: { start: 3 }, content: [{ type: 'listItem', content: [p(text('b'))] }] }] }] },
      ),
    );
    expect(container.querySelector('ul > li')).not.toBeNull();
    const ol = container.querySelector('ul > li ol');
    expect(ol?.getAttribute('start')).toBe('3');
    expect(ol?.textContent).toBe('b');
  });

  it('renders bold, italic and underline marks around the text', () => {
    const { container } = show(doc(p(text('x', [{ type: 'bold' }, { type: 'italic' }, { type: 'underline' }]))));
    // marks wrap in the order given: bold innermost, underline outermost
    expect(container.querySelector('u > em > strong')?.textContent).toBe('x');
  });

  it('renders a table with header cells in the head and spans', () => {
    const { container } = show(
      doc({
        type: 'table',
        content: [
          { type: 'tableRow', content: [{ type: 'tableHeader', attrs: { colspan: 2 }, content: [p(text('Head'))] }] },
          { type: 'tableRow', content: [{ type: 'tableCell', content: [p(text('a'))] }, { type: 'tableCell', attrs: { rowspan: 3 }, content: [p(text('b'))] }] },
        ],
      }),
    );
    expect(container.querySelector('thead th')?.getAttribute('colspan')).toBe('2');
    expect(container.querySelectorAll('tbody td')).toHaveLength(2);
    expect(container.querySelectorAll('td')[1].getAttribute('rowspan')).toBe('3');
  });

  it('renders an image from the media path in a figure with its caption', () => {
    const { container } = show(
      doc(p({ type: 'image', attrs: { src: '/api/v1/media/5', alt: 'A square', caption: 'Cap', credit: 'Me', width: 10, height: 8 } })),
    );
    const img = container.querySelector('figure img');
    expect(img?.getAttribute('src')).toBe('/api/v1/media/5');
    expect(img?.getAttribute('alt')).toBe('A square');
    expect(container.querySelector('figcaption')?.textContent).toBe('Cap - Me');
  });

  it('does not render an image that does not come from the media path', () => {
    const { container } = show(
      doc(
        p({ type: 'image', attrs: { src: 'https://evil.test/x.png', alt: 'x' } }),
        p({ type: 'image', attrs: { src: '/api/v1/admin/media/5/file', alt: 'x' } }),
        p({ type: 'image', attrs: { src: 'javascript:alert(1)', alt: 'x' } }),
        p({ type: 'image', attrs: { alt: 'x' } }),
      ),
    );
    expect(container.querySelector('img')).toBeNull();
  });

  it('renders nothing for an unknown node, and keeps what is around it', () => {
    const { container } = show(doc({ type: 'script', content: [p(text('inside'))] }, { type: 'iframe' }, p(text('kept'))));
    expect(container.textContent).toBe('kept');
  });

  it('renders nothing for a document that is not a doc, or no document', () => {
    expect(show({ type: 'paragraph', content: [text('x')] }).container.textContent).toBe('');
    expect(show(null).container.textContent).toBe('');
    expect(show(undefined).container.textContent).toBe('');
  });

  it('keeps HTML in text as text', () => {
    const { container } = show(doc(p(text('<script>alert(1)</script><img src=x onerror=alert(2)>'))));
    expect(container.querySelector('script')).toBeNull();
    expect(container.querySelector('img')).toBeNull();
    expect(container.textContent).toBe('<script>alert(1)</script><img src=x onerror=alert(2)>');
  });

  it('never gives an element an event handler attribute or a javascript address', () => {
    const { container } = show(
      doc(p(text('x', [{ type: 'link', attrs: { href: 'javascript:alert(1)', onclick: 'alert(1)' } }]), text('y', [{ type: 'link', attrs: { href: 'data:text/html,x' } }]))),
    );
    expect(container.querySelector('a')).toBeNull();
    expect(container.textContent).toBe('xy');
    for (const el of container.querySelectorAll('*')) {
      for (const name of el.getAttributeNames()) expect(name.startsWith('on')).toBe(false);
    }
  });
});

describe('links', () => {
  const link = (href: unknown) => show(doc(p(text('go', [{ type: 'link', attrs: { href } }])))).container.querySelector('a');

  it('a relative path stays in the app', () => {
    const a = link('/biophoton/about');
    expect(a?.getAttribute('href')).toBe('/biophoton/about');
    expect(a?.getAttribute('rel')).toBeNull();
  });
  it('https and http go out with rel noopener noreferrer', () => {
    for (const href of ['https://doi.org/10.1', 'http://example.org/a']) {
      const a = link(href);
      expect(a?.getAttribute('href')).toBe(href);
      expect(a?.getAttribute('rel')).toBe('noopener noreferrer');
    }
  });
  it('mailto and tel are links', () => {
    expect(link('mailto:info@ssasr.org')?.getAttribute('href')).toBe('mailto:info@ssasr.org');
    expect(link('tel:+918762261769')?.getAttribute('href')).toBe('tel:+918762261769');
  });
  it('every other address is only text', () => {
    for (const href of ['javascript:alert(1)', 'JaVaScRiPt:alert(1)', 'data:text/html,x', 'vbscript:x', '//evil.test/x', '/\\evil.test', 'ftp://x.test', 'file:///etc/passwd', 'about:blank', '', ' /x', '/x y', 'x', 42, null, undefined]) {
      expect(link(href), String(href)).toBeNull();
    }
  });
  it('classifyHref and mediaUrl are the rules', () => {
    expect(classifyHref('/a')).toEqual({ kind: 'router', to: '/a' });
    expect(classifyHref('https://a.test')).toEqual({ kind: 'external', href: 'https://a.test' });
    expect(classifyHref('https://')).toBeNull();
    expect(mediaUrl('/api/v1/media/9')).toBe('/api/v1/media/9');
    expect(mediaUrl('/api/v1/media/9 x')).toBeNull();
    expect(mediaUrl(7)).toBeNull();
  });
});