import { cleanup, render } from '@testing-library/react';
import { ThemeProvider } from '@mui/material/styles';
import fc from 'fast-check';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, it } from 'vitest';
import { theme } from '../../theme/theme';
import type { RichNode } from '../api/pages';
import RichText from './RichText';

afterEach(cleanup);

// Feature: ssasr-backend, Property 12: for any valid document the rendered output contains no element created from
// text content (no script, no event handler attribute) and one DOM node per allowed node. Validates: Requirement 10.1.

const hostileText = fc.oneof(
  fc.string({ maxLength: 20 }),
  fc.constantFrom('<script>alert(1)</script>', '<img src=x onerror=alert(1)>', '"><svg onload=alert(1)>', 'javascript:alert(1)', '&lt;b&gt;x', "' onmouseover='x"),
);
const hrefs = fc.constantFrom('/biophoton/about', 'https://doi.org/10.1', 'mailto:a@b.org', 'tel:+911', 'javascript:alert(1)', 'data:text/html,<script>', '//evil.test', 'vbscript:x', '/x" onclick="y');
const mark = fc.oneof(
  fc.constant({ type: 'bold' }),
  fc.constant({ type: 'italic' }),
  fc.constant({ type: 'underline' }),
  hrefs.map((href) => ({ type: 'link', attrs: { href } })),
);
const textNode = fc.record({ type: fc.constant('text'), text: hostileText.filter((s) => s.length > 0), marks: fc.array(mark, { maxLength: 3 }) });
const imageNode = fc.oneof(
  fc.integer({ min: 1, max: 99 }).map((id): RichNode => ({ type: 'image', attrs: { src: `/api/v1/media/${id}`, alt: 'a<b>', caption: '<script>', credit: 'c' } })),
  fc.constantFrom('https://evil.test/x.png', 'javascript:alert(1)', '/x.png').map((src): RichNode => ({ type: 'image', attrs: { src, alt: 'x' } })),
);
const inlineNode: fc.Arbitrary<RichNode> = fc.oneof(
  { weight: 6, arbitrary: textNode as fc.Arbitrary<RichNode> },
  { weight: 1, arbitrary: fc.constant<RichNode>({ type: 'hardBreak' }) },
  { weight: 1, arbitrary: imageNode },
);
const paragraph: fc.Arbitrary<RichNode> = fc.array(inlineNode, { maxLength: 4 }).map((content) => ({ type: 'paragraph', content }));

const { blockNode } = fc.letrec((tie) => ({
  blockNode: fc.oneof(
    { weight: 4, arbitrary: paragraph },
    { weight: 1, arbitrary: fc.constantFrom(3, 4).chain((level) => fc.array(textNode as fc.Arbitrary<RichNode>, { maxLength: 2 }).map((content): RichNode => ({ type: 'heading', attrs: { level }, content }))) },
    { weight: 1, arbitrary: fc.constant<RichNode>({ type: 'horizontalRule' }) },
    { weight: 1, arbitrary: fc.array(paragraph, { maxLength: 2 }).map((content): RichNode => ({ type: 'blockquote', content })) },
    { weight: 2, arbitrary: tie('list') as fc.Arbitrary<RichNode> },
    {
      weight: 1,
      arbitrary: fc
        .array(fc.array(fc.tuple(fc.boolean(), fc.array(paragraph, { minLength: 1, maxLength: 2 })), { minLength: 1, maxLength: 3 }), { minLength: 1, maxLength: 3 })
        .map((rows): RichNode => ({
          type: 'table',
          content: rows.map((cells): RichNode => ({
            type: 'tableRow',
            content: cells.map(([header, content]): RichNode => ({ type: header ? 'tableHeader' : 'tableCell', content })),
          })),
        })),
    },
  ),
  list: fc
    .tuple(fc.boolean(), fc.array(fc.array(fc.oneof(paragraph, tie('list') as fc.Arbitrary<RichNode>), { minLength: 1, maxLength: 2 }), { minLength: 1, maxLength: 3 }))
    .map(([ordered, items]): RichNode => ({ type: ordered ? 'orderedList' : 'bulletList', content: items.map((content): RichNode => ({ type: 'listItem', content })) })),
}));

// nesting depth is bounded so that a generated document stays small
const documentArb = fc.array(blockNode, { maxLength: 5 }).map((content): RichNode => ({ type: 'doc', content }));

interface Counts {
  p: number; h3: number; h4: number; ul: number; ol: number; li: number; blockquote: number; hr: number; table: number; tr: number; cell: number; img: number; br: number;
}
const zero = (): Counts => ({ p: 0, h3: 0, h4: 0, ul: 0, ol: 0, li: 0, blockquote: 0, hr: 0, table: 0, tr: 0, cell: 0, img: 0, br: 0 });

function count(node: RichNode, c: Counts): Counts {
  switch (node.type) {
    case 'paragraph': c.p++; break;
    case 'heading': (node.attrs?.level === 4 ? c.h4++ : c.h3++); break;
    case 'bulletList': c.ul++; break;
    case 'orderedList': c.ol++; break;
    case 'listItem': c.li++; break;
    case 'blockquote': c.blockquote++; break;
    case 'horizontalRule': c.hr++; break;
    case 'table': c.table++; break;
    case 'tableRow': c.tr++; break;
    case 'tableHeader':
    case 'tableCell': c.cell++; break;
    case 'hardBreak': c.br++; break;
    case 'image': if (typeof node.attrs?.src === 'string' && /^\/api\/v1\/media\/\d+$/.test(node.attrs.src)) c.img++; break;
    default: break;
  }
  (node.content ?? []).forEach((child) => count(child, c));
  return c;
}

describe('Property 12: the renderer never executes content', () => {
  it('makes no script or event handler from text, and one element per allowed node', () => {
    fc.assert(
      fc.property(documentArb, (document) => {
        const { container, unmount } = render(
          <ThemeProvider theme={theme}>
            <MemoryRouter>
              <RichText doc={document} />
            </MemoryRouter>
          </ThemeProvider>,
        );
        try {
          // nothing was built from text
          if (container.querySelector('script, iframe, object, embed, svg, style, link, meta')) return false;
          for (const el of container.querySelectorAll('*')) {
            for (const name of el.getAttributeNames()) {
              if (name.startsWith('on') || name === 'style' && /javascript|expression/i.test(el.getAttribute(name) ?? '')) return false;
            }
          }
          for (const a of container.querySelectorAll('a')) {
            const href = a.getAttribute('href') ?? '';
            if (!/^(\/(?!\/)|https?:\/\/|mailto:|tel:)/i.test(href)) return false;
          }
          for (const img of container.querySelectorAll('img')) {
            if (!/^\/api\/v1\/media\/\d+$/.test(img.getAttribute('src') ?? '')) return false;
          }
          // one element per allowed node
          const expected = count(document, zero());
          const got: Counts = {
            p: container.querySelectorAll('p').length,
            h3: container.querySelectorAll('h3').length,
            h4: container.querySelectorAll('h4').length,
            ul: container.querySelectorAll('ul').length,
            ol: container.querySelectorAll('ol').length,
            li: container.querySelectorAll('li').length,
            blockquote: container.querySelectorAll('blockquote').length,
            hr: container.querySelectorAll('hr').length,
            table: container.querySelectorAll('table').length,
            tr: container.querySelectorAll('tr').length,
            cell: container.querySelectorAll('td, th').length,
            img: container.querySelectorAll('img').length,
            br: container.querySelectorAll('br').length,
          };
          return JSON.stringify(got) === JSON.stringify(expected);
        } finally {
          unmount();
        }
      }),
      { numRuns: 150 },
    );
  });

  it('keeps hostile text visible as text', () => {
    fc.assert(
      fc.property(hostileText.filter((s) => s.trim().length > 0 && s.trim() === s), (s) => {
        const { container, unmount } = render(
          <ThemeProvider theme={theme}>
            <MemoryRouter>
              <RichText doc={{ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: s }] }] }} />
            </MemoryRouter>
          </ThemeProvider>,
        );
        const shown = container.textContent;
        unmount();
        return shown === s;
      }),
      { numRuns: 100 },
    );
  });
});