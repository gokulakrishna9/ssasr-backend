import { Fragment } from 'react';
import type { ReactNode } from 'react';
import Box from '@mui/material/Box';
import Divider from '@mui/material/Divider';
import Link from '@mui/material/Link';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import { Link as RouterLink } from 'react-router-dom';
import { apiBase } from '../api/client';
import type { RichNode } from '../api/pages';

/** Documents are checked by the backend (at most 12 levels); this only stops a damaged one from running away. */
const MAX_DEPTH = 24;
const MEDIA_PREFIX = '/api/v1/media/';

/** A Visitor never gets a free address for an image: only the backend's own media path is used. */
export function mediaUrl(src: unknown): string | null {
  if (typeof src !== 'string' || !src.startsWith(MEDIA_PREFIX) || /[\s\\]/.test(src)) return null;
  return apiBase() + src.slice('/api/v1'.length);
}

type LinkKind = { kind: 'router'; to: string } | { kind: 'external'; href: string } | null;

/** Relative paths stay in the app; http, https, mailto and tel go out; anything else is not a link. */
export function classifyHref(href: unknown): LinkKind {
  if (typeof href !== 'string' || href === '' || /[\s\\\u0000-\u001f]/.test(href)) return null;
  if (href.startsWith('/') && !href.startsWith('//')) return { kind: 'router', to: href };
  if (/^(https?:\/\/[^/]|mailto:.|tel:.)/i.test(href)) return { kind: 'external', href };
  return null;
}

const bodySx = { color: 'text.primary', textAlign: 'justify' } as const;

/** Draws an image node another way (the admin preview, whose images carry a `mediaId` and need the access token). */
export type ImageRenderer = (attrs: Record<string, unknown>, key: number) => ReactNode;

// Set for one render of a document; rendering is synchronous, so a module variable is enough and keeps the
// signatures of the helpers below unchanged.
let renderImage: ImageRenderer | undefined;

function marked(node: RichNode, key: number): ReactNode {
  let out: ReactNode = node.text ?? '';
  for (const mark of node.marks ?? []) {
    switch (mark.type) {
      case 'bold':
        out = <strong>{out}</strong>;
        break;
      case 'italic':
        out = <em>{out}</em>;
        break;
      case 'underline':
        out = <u>{out}</u>;
        break;
      case 'link': {
        const target = classifyHref(mark.attrs?.href);
        if (target?.kind === 'router') {
          out = (
            <Link component={RouterLink} to={target.to}>
              {out}
            </Link>
          );
        } else if (target?.kind === 'external') {
          out = (
            <Link href={target.href} rel="noopener noreferrer">
              {out}
            </Link>
          );
        }
        break;
      }
      default:
        break; // an unknown mark is ignored; the text stays
    }
  }
  return <Fragment key={key}>{out}</Fragment>;
}

function inline(nodes: RichNode[] | undefined, depth: number): ReactNode[] {
  return (nodes ?? []).map((node, i) => {
    switch (node.type) {
      case 'text':
        return marked(node, i);
      case 'hardBreak':
        return <br key={i} />;
      case 'image':
        return block(node, i, depth + 1);
      default:
        return null;
    }
  });
}

function cellAttr(value: unknown): number | undefined {
  return typeof value === 'number' && Number.isInteger(value) && value > 1 && value <= 20 ? value : undefined;
}

function block(node: RichNode, key: number, depth: number): ReactNode {
  if (depth > MAX_DEPTH) return null;
  const children = (): ReactNode[] => (node.content ?? []).map((child, i) => block(child, i, depth + 1));
  switch (node.type) {
    case 'paragraph':
      return (
        <Typography key={key} variant="body1" paragraph sx={bodySx}>
          {inline(node.content, depth)}
        </Typography>
      );
    case 'heading': {
      const level = node.attrs?.level === 4 ? 4 : 3;
      return (
        <Typography key={key} variant={level === 4 ? 'h4' : 'h3'} component={level === 4 ? 'h4' : 'h3'} sx={{ color: 'text.secondary', mt: 2, mb: 1 }}>
          {inline(node.content, depth)}
        </Typography>
      );
    }
    case 'bulletList':
    case 'orderedList': {
      const ordered = node.type === 'orderedList';
      const start = ordered && typeof node.attrs?.start === 'number' ? node.attrs.start : undefined;
      return (
        <Box key={key} component={ordered ? 'ol' : 'ul'} start={start} sx={{ pl: 3, my: 1 }}>
          {children()}
        </Box>
      );
    }
    case 'listItem':
      return (
        <Typography key={key} component="li" variant="body1" sx={{ color: 'text.primary', '& > p': { m: 0 } }}>
          {children()}
        </Typography>
      );
    case 'blockquote':
      return (
        <Box key={key} component="blockquote" sx={{ m: 0, my: 2, pl: 2, borderLeft: 3, borderColor: 'divider' }}>
          {children()}
        </Box>
      );
    case 'horizontalRule':
      return <Divider key={key} component="hr" sx={{ my: 2 }} />;
    case 'table':
      return (
        <TableContainer key={key} sx={{ my: 2 }}>
          <Table size="small">
            {tableParts(node, depth)}
          </Table>
        </TableContainer>
      );
    case 'image': {
      if (renderImage) return renderImage(node.attrs ?? {}, key);
      const src = mediaUrl(node.attrs?.src);
      if (!src) return null;
      const alt = typeof node.attrs?.alt === 'string' ? node.attrs.alt : '';
      const caption = typeof node.attrs?.caption === 'string' ? node.attrs.caption : '';
      const credit = typeof node.attrs?.credit === 'string' ? node.attrs.credit : '';
      const width = typeof node.attrs?.width === 'number' ? node.attrs.width : undefined;
      const height = typeof node.attrs?.height === 'number' ? node.attrs.height : undefined;
      return (
        <Box key={key} component="figure" sx={{ m: 0, my: 2 }}>
          <Box component="img" src={src} alt={alt} width={width} height={height} loading="lazy" sx={{ maxWidth: '100%', height: 'auto', display: 'block' }} />
          {(caption || credit) && (
            <Typography component="figcaption" variant="body2" sx={{ color: 'text.secondary', mt: 1 }}>
              {[caption, credit].filter(Boolean).join(' - ')}
            </Typography>
          )}
        </Box>
      );
    }
    default:
      return null; // an unknown node type renders nothing (Requirement 10.1)
  }
}

/** Header rows go in the head, the rest in the body. */
function tableParts(table: RichNode, depth: number): ReactNode {
  const rows = table.content ?? [];
  const isHeaderRow = (row: RichNode) => (row.content ?? []).length > 0 && (row.content ?? []).every((c) => c.type === 'tableHeader');
  const headRows = rows.filter(isHeaderRow);
  const bodyRows = rows.filter((r) => !isHeaderRow(r));
  const renderRow = (row: RichNode, i: number) => (
    <TableRow key={i}>
      {(row.content ?? []).map((cell, j) => {
        if (cell.type !== 'tableHeader' && cell.type !== 'tableCell') return null;
        const header = cell.type === 'tableHeader';
        return (
          <TableCell key={j} component={header ? 'th' : 'td'} scope={header ? 'col' : undefined} colSpan={cellAttr(cell.attrs?.colspan)} rowSpan={cellAttr(cell.attrs?.rowspan)} sx={header ? { fontWeight: 700 } : undefined}>
            {(cell.content ?? []).map((c, k) => block(c, k, depth + 3))}
          </TableCell>
        );
      })}
    </TableRow>
  );
  return (
    <>
      {headRows.length > 0 && <TableHead>{headRows.map(renderRow)}</TableHead>}
      <TableBody>{bodyRows.map(renderRow)}</TableBody>
    </>
  );
}

export interface RichTextProps {
  /** A TipTap document as the public API returns it. */
  doc: RichNode | null | undefined;
  /** Only for the admin preview. */
  imageRenderer?: ImageRenderer;
}

/**
 * Shows a TipTap document. It switches on the node type and builds React elements, so text is always text: nothing is
 * parsed as HTML and `dangerouslySetInnerHTML` is not used. An unknown node renders nothing.
 */
export default function RichText({ doc, imageRenderer }: RichTextProps) {
  if (!doc || doc.type !== 'doc') return null;
  renderImage = imageRenderer;
  try {
    return <>{(doc.content ?? []).map((node, i) => block(node, i, 1))}</>;
  } finally {
    renderImage = undefined;
  }
}