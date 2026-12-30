import FormControlLabel from '@mui/material/FormControlLabel';
import MenuItem from '@mui/material/MenuItem';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { BREAKPOINTS, CARD_STYLES } from '../../cms/layout/types';
import type { Breakpoint, CardStyle, SectionLayout } from '../../cms/layout/types';

export const breakpointLabel: Record<Breakpoint, string> = {
  xs: 'Width on phones',
  sm: 'Width on tablets',
  md: 'Width on small desktops',
  lg: 'Width on large desktops',
};

export const cardStyleLabel: Record<CardStyle, string> = {
  PLAIN: 'Plain (as today)',
  RAISED: 'Raised card',
  OUTLINED: 'Outlined card',
  TINTED: 'Tinted card',
};

const fractions: Record<number, string> = { 12: 'full width', 9: 'three quarters', 8: 'two thirds', 6: 'half', 4: 'a third', 3: 'a quarter' };

/** "6 of 12 (half)": the label of a width, so an Editor sees what a number means. */
export function widthLabel(columns: number): string {
  return fractions[columns] ? `${columns} of 12 (${fractions[columns]})` : `${columns} of 12`;
}

const WIDTHS = Array.from({ length: 12 }, (_, i) => 12 - i);

/**
 * The layout of one section (layout spec, Requirement 10.1): its width at each screen size, whether it starts a new
 * row, and its card style. Every control is a labelled MUI form control, so it works with the keyboard alone (10.5),
 * and the defaults are shown as values, not as empty fields (10.6).
 */
export default function LayoutControls({ value, onChange, idPrefix }: { value: SectionLayout; onChange: (next: SectionLayout) => void; idPrefix: string }) {
  return (
    <Stack spacing={1.5} component="fieldset" sx={{ border: 1, borderColor: 'divider', borderRadius: 1, p: 2, m: 0 }}>
      <Typography component="legend" variant="subtitle2" sx={{ px: 0.5 }}>
        Layout
      </Typography>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
        {BREAKPOINTS.map((bp) => (
          <TextField
            key={bp}
            id={`${idPrefix}-width-${bp}`}
            select
            size="small"
            label={breakpointLabel[bp]}
            value={value[bp]}
            onChange={(e) => onChange({ ...value, [bp]: Number(e.target.value) })}
            sx={{ minWidth: 190, flex: 1 }}
          >
            {WIDTHS.map((w) => (
              <MenuItem key={w} value={w}>
                {widthLabel(w)}
              </MenuItem>
            ))}
          </TextField>
        ))}
      </Stack>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems={{ md: 'center' }}>
        <TextField
          id={`${idPrefix}-card-style`}
          select
          size="small"
          label="Card style"
          value={value.cardStyle}
          onChange={(e) => onChange({ ...value, cardStyle: e.target.value as CardStyle })}
          sx={{ minWidth: 220 }}
        >
          {CARD_STYLES.map((s) => (
            <MenuItem key={s} value={s}>
              {cardStyleLabel[s]}
            </MenuItem>
          ))}
        </TextField>
        <FormControlLabel
          control={<Switch checked={value.newRow} onChange={(e) => onChange({ ...value, newRow: e.target.checked })} />}
          label="Start a new row"
        />
      </Stack>
    </Stack>
  );
}
