import { TABLE_LIMITS } from '../../cms/components/table/types';
import { bytesOf, textOf } from './bytes';
import type { ColumnKind, DataTableConfig, TableCell } from '../../cms/components/table/types';

/**
 * Excel (.xlsx) and CSV to Table_Data, in the Editor's browser (layout spec, Requirements 13.1 to 13.4). The file is
 * read here and never sent to the backend; only the table is saved, as a DATA_TABLE section.
 */

/** A cell as the readers give it. */
export type RawCell = string | number | boolean | Date | null | undefined;

export interface SpreadsheetSource {
  format: 'xlsx' | 'csv';
  sheets: { name: string; rows: RawCell[][] }[];
}

export interface ImportedTable {
  config: DataTableConfig;
  /** What did not come over, in words for the Editor. */
  dropped: string[];
}

/** A file over a limit, or one that cannot be read; the message names the limit. */
export class SheetImportError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'SheetImportError';
  }
}

const number = new Intl.NumberFormat('en-IN');

export function isCsv(file: File): boolean {
  return /\.csv$/i.test(file.name) || file.type === 'text/csv';
}

/** Step 1: the sheets of the file. CSV has one; every CSV cell is text. */
export async function readSpreadsheet(file: File): Promise<SpreadsheetSource> {
  if (isCsv(file)) {
    const { default: Papa } = await import('papaparse');
    const parsed = Papa.parse<string[]>(await textOf(file), { skipEmptyLines: 'greedy' });
    if (parsed.errors.length > 0 && parsed.data.length === 0) {
      throw new SheetImportError(`The CSV file cannot be read: ${parsed.errors[0].message}.`);
    }
    return { format: 'csv', sheets: [{ name: file.name.replace(/\.csv$/i, ''), rows: parsed.data }] };
  }
  // One thread: the tables are small (2,000 rows at most), and workers would need their own script policy.
  const { default: readXlsxFile } = await import('read-excel-file/universal-single-thread');
  try {
    const sheets = await readXlsxFile(await bytesOf(file));
    return { format: 'xlsx', sheets: sheets.map((s) => ({ name: s.sheet, rows: s.data as RawCell[][] })) };
  } catch {
    throw new SheetImportError('The file cannot be read as an Excel workbook (.xlsx). Save it as .xlsx or CSV and try again.');
  }
}

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;
const CSV_NUMBER = /^-?(\d+|\d{1,3}(,\d{3})+)(\.\d+)?$/;

function isRealIsoDate(text: string): boolean {
  if (!ISO_DATE.test(text)) return false;
  const d = new Date(`${text}T00:00:00Z`);
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === text;
}

function isEmpty(cell: RawCell): boolean {
  return cell === null || cell === undefined || (typeof cell === 'string' && cell.trim() === '');
}

/** The kind a single non-empty cell suggests. */
function kindOf(cell: RawCell, format: 'xlsx' | 'csv'): ColumnKind {
  if (cell instanceof Date) return 'date';
  if (typeof cell === 'number') return Number.isFinite(cell) ? 'number' : 'text';
  if (typeof cell === 'boolean') return 'boolean';
  const text = String(cell).trim();
  if (format === 'csv') {
    if (CSV_NUMBER.test(text)) return 'number';
    if (isRealIsoDate(text)) return 'date';
    if (/^(true|false)$/i.test(text)) return 'boolean';
  }
  return 'text';
}

function isoDate(d: Date): string {
  // the readers give a date as midnight UTC of that day
  return d.toISOString().slice(0, 10);
}

/** The text of any cell, as a text column shows it. */
function asText(cell: RawCell): string {
  if (cell instanceof Date) return isoDate(cell);
  if (typeof cell === 'boolean') return cell ? 'TRUE' : 'FALSE';
  return String(cell).trim();
}

function convert(cell: RawCell, kind: ColumnKind): TableCell {
  if (isEmpty(cell)) return null;
  switch (kind) {
    case 'number':
      return typeof cell === 'number' ? cell : Number(String(cell).trim().replace(/,/g, ''));
    case 'date':
      return cell instanceof Date ? isoDate(cell) : String(cell).trim();
    case 'boolean':
      return typeof cell === 'boolean' ? cell : /^true$/i.test(String(cell).trim());
    default:
      return asText(cell);
  }
}

/** Steps 2 to 5: header row, column kinds, values and limits. */
export function toTableData(rowsIn: RawCell[][], options: { headerRow: boolean; format: 'xlsx' | 'csv' }): ImportedTable {
  // drop empty rows at the end and empty columns at the right
  const rows = rowsIn.map((r) => [...r]);
  while (rows.length > 0 && rows[rows.length - 1].every(isEmpty)) rows.pop();
  const width = rows.reduce((w, r) => {
    let last = r.length - 1;
    while (last >= 0 && isEmpty(r[last])) last -= 1;
    return Math.max(w, last + 1);
  }, 0);
  if (rows.length === 0 || width === 0) throw new SheetImportError('The sheet is empty.');
  if (width > TABLE_LIMITS.columns) {
    throw new SheetImportError(`The sheet has ${width} columns; a table can have at most ${TABLE_LIMITS.columns}.`);
  }
  const header = options.headerRow ? rows[0] : null;
  const body = options.headerRow ? rows.slice(1) : rows;
  if (body.length > TABLE_LIMITS.rows) {
    throw new SheetImportError(`The sheet has ${number.format(body.length)} rows; a table can have at most ${number.format(TABLE_LIMITS.rows)}.`);
  }

  const kinds: ColumnKind[] = [];
  for (let c = 0; c < width; c += 1) {
    const seen = new Set<ColumnKind>();
    for (const r of body) if (!isEmpty(r[c])) seen.add(kindOf(r[c], options.format));
    kinds.push(seen.size === 1 ? [...seen][0] : 'text');
  }
  const columns = kinds.map((kind, c) => {
    const given = header && !isEmpty(header[c]) ? asText(header[c]).slice(0, 200) : '';
    return { name: given || `Column ${c + 1}`, kind, shown: true };
  });

  const dropped: string[] = [];
  if (options.format === 'xlsx') dropped.push('Formatting, colours, comments, images, charts and macros');
  const cut: string[] = [];
  const data: TableCell[][] = body.map((r, i) =>
    kinds.map((kind, c) => {
      const value = convert(r[c], kind);
      if (typeof value === 'string' && value.length > TABLE_LIMITS.cellText) {
        cut.push(`row ${i + 1}, column ${c + 1}`);
        return value.slice(0, TABLE_LIMITS.cellText);
      }
      return value;
    }),
  );
  if (cut.length > 0) {
    dropped.push(`Text over ${number.format(TABLE_LIMITS.cellText)} characters was cut in ${cut.length === 1 ? cut[0] : `${cut.length} cells (${cut.slice(0, 5).join('; ')}${cut.length > 5 ? '; ...' : ''})`}`);
  }
  const config: DataTableConfig = { columns, rows: data };
  const bytes = new TextEncoder().encode(JSON.stringify(config)).length;
  if (bytes > TABLE_LIMITS.bytes) {
    throw new SheetImportError(`The table is ${Math.ceil(bytes / 1024)} KB; a table can be at most ${TABLE_LIMITS.bytes / 1024} KB. Import fewer rows or columns.`);
  }
  return { config, dropped };
}
