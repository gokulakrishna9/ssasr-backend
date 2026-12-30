import { alpha } from '@mui/material/styles';
import type { Theme } from '@mui/material/styles';
import type { SystemStyleObject } from '@mui/system';
import type { CardStyle } from './types';

/**
 * The surface of a RAISED section: always different from the page background, so the card stands out (Requirement
 * 9.4). A light tint of the secondary colour over the paper colour.
 */
export function raisedSurface(theme: Theme): string {
  return alpha(theme.palette.secondary.main, 0.05);
}

/**
 * What each Card_Style changes on the section's ContentCard. PLAIN is today's card and changes nothing, so a page
 * whose sections are all PLAIN looks as it does today.
 */
export function cardStyleSx(style: CardStyle): ((theme: Theme) => SystemStyleObject<Theme>) | undefined {
  switch (style) {
    case 'PLAIN':
      return undefined;
    case 'RAISED':
      return (theme) => ({ backgroundColor: raisedSurface(theme), boxShadow: theme.shadows[6] });
    case 'OUTLINED':
      return (theme) => ({ boxShadow: 'none', border: `1px solid ${theme.palette.divider}` });
    case 'TINTED':
      return (theme) => ({ boxShadow: 'none', backgroundColor: alpha(theme.palette.primary.main, 0.06) });
  }
}
