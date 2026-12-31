/** Table_Data (layout spec, Requirements 13.3 to 13.6): named columns of one kind each, and rows of plain values. */
export type ColumnKind = 'text' | 'number' | 'date' | 'boolean';

export interface TableColumn {
  name: string;
  kind: ColumnKind;
  /** Hidden columns stay in the data; the Editor can show them again. */
  shown: boolean;
}

export type TableCell = string | number | boolean | null;

export interface DataTableConfig {
  caption?: string;
  columns: TableColumn[];
  rows: TableCell[][];
}

/** The limits the backend checks too (`DataTableComponent`, Requirement 13.4). */
export const TABLE_LIMITS = {
  rows: 2000,
  columns: 50,
  bytes: 256 * 1024,
  cellText: 1000,
} as const;
