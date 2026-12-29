import type { ReactNode } from 'react';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TableRow from '@mui/material/TableRow';
import { mergeSx } from '../../layout/sx';
import type { WithSx } from '../../layout/types';

export interface ResponsiveTableColumn {
  key: string;
  label: string;
}

export interface ResponsiveTableProps extends WithSx {
  columns: readonly ResponsiveTableColumn[];
  rows: Record<string, ReactNode>[];
  /** Accessible name of the table and of its scroll region. */
  caption: string;
  /** Narrowest width before the table scrolls sideways inside its own container (Req 15.3). */
  minWidth?: number;
}

/**
 * A table that scrolls horizontally inside its own container on narrow screens, so the page itself
 * never scrolls sideways (content-gaps Req 7.3, 10.1, 15.3). The container is a focusable, labelled
 * region so keyboard users can scroll it.
 */
export default function ResponsiveTable({ columns, rows, caption, minWidth = 560, sx }: ResponsiveTableProps) {
  return (
    <TableContainer
      role="region"
      aria-label={caption}
      tabIndex={0}
      sx={mergeSx({ overflowX: 'auto', maxWidth: '100%' }, sx)}
    >
      <Table size="small" aria-label={caption} sx={{ minWidth }}>
        <TableHead>
          <TableRow>
            {columns.map((c) => (
              <TableCell key={c.key} component="th" scope="col" sx={{ fontWeight: 700 }}>
                {c.label}
              </TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.map((row, i) => (
            <TableRow key={i}>
              {columns.map((c) => (
                <TableCell key={c.key}>{row[c.key]}</TableCell>
              ))}
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
