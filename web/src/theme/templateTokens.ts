import type { PaletteColor, PaletteColorOptions } from '@mui/material/styles';

/** Card, button and paper radius = theme.shape.borderRadius * 2.5 (Template Paper.tsx, Button.tsx). */
export const CARD_RADIUS_FACTOR = 2.5;

/** Soft shadow for menus and floating panels (Template shadows.ts). */
export const customShadows: string[] = [
  '1px 17px 44px 0px #03022912',
  '0px 1px 2px 0px #0302290f, 0px 4px 14px 0px #0302290d',
  '0px 2px 4px 0px #03022914, 0px 12px 28px 0px #03022920',
];

/** Template colors adopted for text, surfaces, neutrals and status (Template colors.ts, palette.ts). */
export const templateColors = {
  page: '#F1F3F8',
  paper: '#FFFFFF',
  textPrimary: '#030229',
  textSecondary: '#333333',
  textDisabled: '#A1A1AC',
  neutral: {
    light: '#E0E5F2',
    main: '#A1A1AC',
    dark: '#717178',
    darker: '#555555',
  },
  success: '#3A974C',
  warning: '#FFD66B',
  error: {
    light: '#FF8F6B',
    main: '#D11A2A',
    dark: '#A71522',
  },
} as const;

/** Background and text color of one project status chip. */
export interface StatusColor {
  bg: string;
  text: string;
}

/**
 * Project status chip colors (content-gaps Req 3.3): shades of the site's grey, teal and orange,
 * darker as a project moves along the pipeline. Each pair passes WCAG AA (theme.test.ts).
 */
export const projectStatusColors = {
  concept: { bg: '#E0E5F2', text: '#030229' },
  'fundamental-research': { bg: '#555555', text: '#FFFFFF' },
  'technology-development': { bg: '#02706C', text: '#FFFFFF' },
  validation: { bg: '#014A47', text: '#FFFFFF' },
  prototype: { bg: '#A64D00', text: '#FFFFFF' },
  pilot: { bg: '#6E3300', text: '#FFFFFF' },
  translation: { bg: '#2B2B2B', text: '#FFFFFF' },
  completed: { bg: '#FFFFFF', text: '#333333' },
} as const satisfies Record<string, StatusColor>;

declare module '@mui/material/styles' {
  interface Theme {
    customShadows: string[];
  }
  interface ThemeOptions {
    customShadows?: string[];
  }
  interface Palette {
    neutral: PaletteColor & { darker: string };
    transparent: { primary: PaletteColor; secondary: PaletteColor };
    projectStatus: Record<keyof typeof projectStatusColors, StatusColor>;
  }
  interface PaletteOptions {
    neutral?: PaletteColorOptions & { darker?: string };
    transparent?: { primary: PaletteColorOptions; secondary: PaletteColorOptions };
    projectStatus?: Record<keyof typeof projectStatusColors, StatusColor>;
  }
}
