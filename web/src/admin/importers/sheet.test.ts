import { describe, expect, it } from 'vitest';
import { TABLE_LIMITS } from '../../cms/components/table/types';
import { asFile, workbook } from './__fixtures__/samples';
import { SheetImportError, readSpreadsheet, toTableData } from './sheet';
import type { RawCell } from './sheet';

/** Layout spec, Requirements 13.1 to 13.4 and 18.9: Excel and CSV to Table_Data. */

const xlsx = async () => readSpreadsheet(await asFile(await workbook(), 'instruments.xlsx', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'));
const csv = async (text: string) => readSpreadsheet(new File([text], 'data.csv', { type: 'text/csv' }));

describe('Excel workbooks', () => {
  it('lists every sheet so the Editor can choose one', async () => {
    const source = await xlsx();
    expect(source.format).toBe('xlsx');
    expect(source.sheets.map((s) => s.name)).toEqual(['Instruments', 'Notes']);
  });

  it('takes numbers, dates, yes/no and the stored value of a formula, and leaves a merged cell in its first cell only', async () => {
    const source = await xlsx();
    const { config, dropped } = toTableData(source.sheets[0].rows, { headerRow: true, format: 'xlsx' });
    expect(config.columns).toEqual([
      { name: 'Name', kind: 'text', shown: true },
      { name: 'Count', kind: 'number', shown: true },
      { name: 'Bought', kind: 'date', shown: true },
      { name: 'Working', kind: 'boolean', shown: true },
      { name: 'Double', kind: 'number', shown: true },
    ]);
    expect(config.rows).toEqual([
      ['PMT', 2, '2024-01-01', true, 4],
      ['Dark box', null, '2024-01-15', false, 0],
    ]);
    expect(dropped).toContain('Formatting, colours, comments, images, charts and macros');
  });

  it('names the columns "Column 1" and so on without a header row', async () => {
    const source = await xlsx();
    const { config } = toTableData(source.sheets[1].rows, { headerRow: false, format: 'xlsx' });
    expect(config.columns.map((c) => c.name)).toEqual(['Column 1']);
    expect(config.rows).toEqual([['Note'], ['Calibrate weekly']]);
  });

  it('refuses a file that is not a workbook', async () => {
    await expect(readSpreadsheet(new File(['not a zip'], 'x.xlsx'))).rejects.toBeInstanceOf(SheetImportError);
  });
});

describe('CSV files', () => {
  it('reads every cell as text and finds numbers, ISO dates and TRUE/FALSE columns', async () => {
    const source = await csv('Name,Count,Date,Ready,Mixed\nPMT,"1,200",2024-03-05,TRUE,12\nBox,3.5,2024-03-06,false,twelve\n,,,,\n');
    expect(source.format).toBe('csv');
    const { config, dropped } = toTableData(source.sheets[0].rows, { headerRow: true, format: 'csv' });
    expect(config.columns.map((c) => c.kind)).toEqual(['text', 'number', 'date', 'boolean', 'text']);
    expect(config.rows).toEqual([
      ['PMT', 1200, '2024-03-05', true, '12'],
      ['Box', 3.5, '2024-03-06', false, 'twelve'],
    ]);
    expect(dropped).toEqual([]);
  });

  it('keeps a date that is not real as text', async () => {
    const { config } = toTableData((await csv('Day\n2024-02-30\n')).sheets[0].rows, { headerRow: true, format: 'csv' });
    expect(config.columns[0].kind).toBe('text');
  });
});

describe('limits (Requirement 13.4)', () => {
  const grid = (rows: number, cols: number, cell: RawCell = 'x'): RawCell[][] => Array.from({ length: rows }, () => Array.from({ length: cols }, () => cell));

  it('refuses more than 50 columns and more than 2,000 rows, naming the limit', () => {
    expect(() => toTableData(grid(2, TABLE_LIMITS.columns + 1), { headerRow: false, format: 'csv' })).toThrow('a table can have at most 50');
    expect(() => toTableData(grid(TABLE_LIMITS.rows + 1, 2), { headerRow: false, format: 'csv' })).toThrow('a table can have at most 2,000');
    expect(toTableData(grid(TABLE_LIMITS.rows + 1, 2), { headerRow: true, format: 'csv' }).config.rows).toHaveLength(TABLE_LIMITS.rows);
  });

  it('refuses a table over 256 KB', () => {
    expect(() => toTableData(grid(400, 10, 'y'.repeat(900)), { headerRow: false, format: 'csv' })).toThrow(/at most 256 KB/);
  });

  it('cuts text over 1,000 characters and says where', () => {
    const { config, dropped } = toTableData([['Notes'], ['z'.repeat(1500)]], { headerRow: true, format: 'csv' });
    expect((config.rows[0][0] as string).length).toBe(TABLE_LIMITS.cellText);
    expect(dropped[0]).toMatch(/cut in row 1, column 1/);
  });

  it('refuses an empty sheet', () => {
    expect(() => toTableData([[null, ''], []], { headerRow: false, format: 'csv' })).toThrow('The sheet is empty.');
  });
});
