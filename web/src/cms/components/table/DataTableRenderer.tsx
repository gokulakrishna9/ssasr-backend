import Box from '@mui/material/Box';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import Typography from '@mui/material/Typography';
import type { ColumnKind, DataTableConfig, TableCell as Cell } from './types';

const numberFormat = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 6 });
const dateFormat = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });

/** A cell as a Visitor reads it: numbers and dates in Indian English, yes/no for booleans, nothing for empty. */
export function formatCell(value: Cell, kind: ColumnKind): string {
  if (value === null || value === undefined) return '';
  if (kind === 'number' && typeof value === 'number') return numberFormat.format(value);
  if (kind === 'date' && typeof value === 'string') {
    const d = new Date(`${value}T00:00:00Z`);
    return Number.isNaN(d.getTime()) ? value : dateFormat.format(d);
  }
  if (kind === 'boolean' && typeof value === 'boolean') return value ? 'Yes' : 'No';
  return String(value);
}

/**
 * A DATA_TABLE section (layout spec, Requirement 13.6): an accessible table with column headers, inside a region that
 * scrolls sideways on narrow screens and can be scrolled with the keyboard, so the page itself never scrolls sideways.
 */
export default function DataTableRenderer({ config, label }: { config: DataTableConfig; label?: string }) {
  const shown = (config.columns ?? []).map((c, i) => ({ ...c, index: i })).filter((c) => c.shown);
  if (shown.length === 0) return null;
  const name = config.caption || label || 'Table';
  return (
    <Box role="region" aria-label={name} tabIndex={0} data-card-exempt="data table" sx={{ overflowX: 'auto', maxWidth: '100%', '&:focus-visible': { outline: '2px solid', outlineColor: 'primary.main' } }}>
      <Table size="small" sx={{ minWidth: Math.min(shown.length * 140, 900) }}>
        {config.caption && (
          <Typography component="caption" variant="body2" sx={{ captionSide: 'top', textAlign: 'left', color: 'text.secondary', px: 0, pt: 0 }}>
            {config.caption}
          </Typography>
        )}
        <TableHead>
          <TableRow>
            {shown.map((c) => (
              <TableCell key={c.index} component="th" scope="col" align={c.kind === 'number' ? 'right' : 'left'} sx={{ fontWeight: 700 }}>
                {c.name}
              </TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {(config.rows ?? []).map((row, r) => (
            <TableRow key={r}>
              {shown.map((c) => (
                <TableCell key={c.index} align={c.kind === 'number' ? 'right' : 'left'}>
                  {formatCell(row[c.index] ?? null, c.kind)}
                </TableCell>
              ))}
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Box>
  );
}
