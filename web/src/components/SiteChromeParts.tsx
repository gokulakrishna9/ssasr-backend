import type { ReactNode } from 'react';
import { Link as RouterLink } from 'react-router-dom';
import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import useMediaQuery from '@mui/material/useMediaQuery';
import type { SxProps, Theme } from '@mui/material/styles';
import ComponentImage from '../cms/components/ComponentImage';
import { HEADER_COLLAPSE_QUERY } from '../theme/theme';
import type { ChromeHeight, ChromeItem, ChromePart, ChromeTextStyle } from '../cms/api/siteChrome';

/**
 * The Logo, Title and Extra_Items of the header and footer (layout spec, Requirements 15.2 to 15.5). Texts are plain;
 * images draw through ComponentImage, so the admin preview can show unsaved and uncleared ones.
 */

/** Logo heights in px; the header scales them down on smaller screens. */
export const LOGO_HEIGHTS: Record<ChromeHeight, number> = { SMALL: 32, MEDIUM: 48, LARGE: 64 };
/** Heights of image items in px. */
export const ITEM_HEIGHTS: Record<ChromeHeight, number> = { SMALL: 24, MEDIUM: 32, LARGE: 48 };

const TEXT_STYLES: Record<ChromeTextStyle, { fontSize: string; fontWeight: number }> = {
  TITLE: { fontSize: '1rem', fontWeight: 700 },
  SUBTITLE: { fontSize: '0.9375rem', fontWeight: 400 },
  SMALL: { fontSize: '0.8125rem', fontWeight: 400 },
};

/** A link of an item: a page of this site through the router, any other address as a plain link. */
export function ChromeLink({ href, children, onNavigate, sx }: { href: string; children: ReactNode; onNavigate?: () => void; sx?: SxProps<Theme> }) {
  const base = { color: 'inherit', textDecoration: 'none', '&:hover': { textDecoration: 'underline' }, minWidth: 0, display: 'inline-flex', alignItems: 'center' } as const;
  const style = [base, ...(Array.isArray(sx) ? sx : [sx])];
  if (href.startsWith('/')) {
    return (
      <Box component={RouterLink} to={href} onClick={onNavigate} sx={style}>
        {children}
      </Box>
    );
  }
  return (
    <Box component="a" href={href} onClick={onNavigate} sx={style}>
      {children}
    </Box>
  );
}

/** One Extra_Item. `oneLine` keeps a text on one line with an ellipsis, as the header needs. */
export function ChromeItemView({ item, oneLine = false, onNavigate }: { item: ChromeItem; oneLine?: boolean; onNavigate?: () => void }) {
  const content =
    item.kind === 'TEXT' ? (
      <Typography component="span" variant="inherit" noWrap={oneLine} sx={{ ...TEXT_STYLES[item.style], color: 'inherit', lineHeight: 1.3, display: 'block', minWidth: 0 }}>
        {item.text}
      </Typography>
    ) : (
      <ComponentImage image={item.image} sx={{ display: 'block', height: ITEM_HEIGHTS[item.height], width: 'auto', maxWidth: '100%', flexShrink: 0 }} />
    );
  return item.link ? (
    <ChromeLink href={item.link} onNavigate={onNavigate}>
      {content}
    </ChromeLink>
  ) : (
    content
  );
}

/** True when the part has anything to show. */
export function hasChromeContent(part: ChromePart | null | undefined): part is ChromePart {
  return Boolean(part && (part.logo || part.title || part.extras.length > 0));
}

/**
 * The footer's row (Requirement 15.4): its Logo, Title and Extra_Items above today's columns. On desktop the row is one
 * line and long texts end with an ellipsis, so the footer stays within its height budget (owner, D-1); at the header
 * breakpoint and below it wraps (Requirement 15.11). Nothing is drawn without published content. `collapsed` is for
 * the admin preview; on the website the row follows the window.
 */
export function FooterChromeRow({ part, collapsed: forcedCollapsed }: { part: ChromePart | null | undefined; collapsed?: boolean }) {
  const windowCollapsed = useMediaQuery(HEADER_COLLAPSE_QUERY);
  const wrap = forcedCollapsed ?? windowCollapsed;
  if (!hasChromeContent(part)) return null;
  const home = part.logo || part.title;
  return (
    <Box
      data-footer-chrome=""
      data-one-line={wrap ? undefined : ''}
      sx={{
        display: 'flex',
        flexWrap: wrap ? 'wrap' : 'nowrap',
        overflow: wrap ? undefined : 'hidden',
        alignItems: 'center',
        columnGap: 3,
        rowGap: 1.5,
        pb: 1,
        mb: 1,
        borderBottom: '1px solid',
        borderColor: 'grey.800',
      }}
    >
      {home && (
        // on narrow screens a wide logo and a long title wrap onto two lines instead of pushing past the edge
        <ChromeLink href="/" sx={{ gap: 1.5, color: 'common.white', flexWrap: wrap ? 'wrap' : 'nowrap', maxWidth: '100%', flex: wrap ? undefined : '0 1 auto' }}>
          {part.logo && (
            <ComponentImage image={part.logo.image} fallbackAlt="SSASR" sx={{ display: 'block', height: LOGO_HEIGHTS[part.logo.height], width: 'auto', maxWidth: '100%', flexShrink: 0 }} />
          )}
          {part.title && (
            <Typography
              component="span"
              variant="inherit"
              noWrap={!wrap}
              sx={{ fontWeight: 700, fontSize: '1rem', color: 'common.white', minWidth: 0, overflowWrap: wrap ? 'anywhere' : undefined }}
            >
              {part.title.text}
            </Typography>
          )}
        </ChromeLink>
      )}
      {part.extras.map((item) => (
        <Box
          key={item.id}
          data-chrome-item={item.kind}
          sx={wrap ? { minWidth: 0, maxWidth: '100%', overflowWrap: 'anywhere' } : { minWidth: 0, maxWidth: 320, flex: '0 1 auto' }}
        >
          <ChromeItemView item={item} oneLine={!wrap} />
        </Box>
      ))}
    </Box>
  );
}