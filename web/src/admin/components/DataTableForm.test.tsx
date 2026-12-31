import { afterEach, describe, expect, it } from 'vitest';
import { useState } from 'react';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../../theme/theme';
import { findComponent } from '../../cms/components/registry';
import type { DataTableConfig } from '../../cms/components/table/types';
import { asFile, workbook } from '../importers/__fixtures__/samples';
import DataTableForm from './DataTableForm';

/** Layout spec, Requirements 13.1 to 13.6 and 18.11: the editor of a table section and its import dialog. */

let latest: DataTableConfig | null = null;
function Harness({ initial }: { initial: DataTableConfig }) {
  const [value, setValue] = useState(initial);
  latest = value;
  return <DataTableForm idPrefix="t" value={value} onChange={setValue} />;
}
const show = (initial: DataTableConfig) =>
  render(
    <ThemeProvider theme={theme}>
      <Harness initial={initial} />
    </ThemeProvider>,
  );

afterEach(() => {
  cleanup();
  latest = null;
});

const csv = (text: string) => new File([text], 'data.csv', { type: 'text/csv' });

describe('DataTableForm', () => {
  it('starts without data, and cannot be saved until a file is imported', () => {
    const entry = findComponent('DATA_TABLE')!;
    const fresh = entry.defaultConfig() as DataTableConfig;
    expect(fresh).toEqual({ columns: [], rows: [] });
    expect(entry.ready(fresh)).toBe(false);
    show(fresh);
    expect(screen.getByText(/No data yet/)).toBeInTheDocument();
  });

  it('imports a CSV file: shows the kinds and the table first, then uses it', async () => {
    show({ columns: [], rows: [] });
    await userEvent.click(screen.getByRole('button', { name: 'Import Excel or CSV' }));
    const dialog = await screen.findByRole('dialog', { name: 'Import a table from Excel or CSV' });
    const use = within(dialog).getByRole('button', { name: 'Use this table' });
    expect(use).toBeDisabled();
    await userEvent.upload(within(dialog).getByLabelText('Choose a spreadsheet file'), csv('Name,Count\nMicroscope,2\nCentrifuge,1\n'));
    expect(await within(dialog).findByText('Name: text')).toBeInTheDocument();
    expect(within(dialog).getByText('Count: numbers')).toBeInTheDocument();
    expect(within(dialog).getByText('2 rows.')).toBeInTheDocument();
    expect(within(dialog).getByRole('cell', { name: 'Microscope' })).toBeInTheDocument();

    // without a header row the first row is data and the columns get names
    await userEvent.click(within(dialog).getByRole('checkbox', { name: 'The first row holds the column names' }));
    expect(within(dialog).getByText('3 rows.')).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole('checkbox', { name: 'The first row holds the column names' }));

    await userEvent.click(use);
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(latest?.columns.map((c) => [c.name, c.kind, c.shown])).toEqual([
      ['Name', 'text', true],
      ['Count', 'number', true],
    ]);
    expect(latest?.rows).toEqual([
      ['Microscope', 2],
      ['Centrifuge', 1],
    ]);
    expect(screen.getByText('2 rows, 2 columns.')).toBeInTheDocument();
  });

  it('chooses a sheet of an Excel workbook', async () => {
    show({ columns: [], rows: [] });
    await userEvent.click(screen.getByRole('button', { name: 'Import Excel or CSV' }));
    const dialog = await screen.findByRole('dialog');
    const file = await asFile(await workbook(), 'instruments.xlsx', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet');
    await userEvent.upload(within(dialog).getByLabelText('Choose a spreadsheet file'), file);
    const sheet = await within(dialog).findByRole('combobox', { name: 'Sheet' });
    await userEvent.click(sheet);
    const options = within(screen.getByRole('listbox')).getAllByRole('option');
    expect(options.length).toBeGreaterThan(1);
    await userEvent.click(options[1]);
    expect(within(dialog).getByRole('combobox', { name: 'Sheet' })).toHaveTextContent(options[1].textContent ?? '');
  });

  it('tells what a file that cannot be imported lacks', async () => {
    show({ columns: [], rows: [] });
    await userEvent.click(screen.getByRole('button', { name: 'Import Excel or CSV' }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.upload(within(dialog).getByLabelText('Choose a spreadsheet file'), csv(''));
    expect(await within(dialog).findByRole('alert')).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Use this table' })).toBeDisabled();
  });

  it('sets the caption and the columns visitors see, and keeps the caption on a new import', async () => {
    show({ columns: [{ name: 'Name', kind: 'text', shown: true }, { name: 'Note', kind: 'text', shown: true }], rows: [['A', 'x']] });
    await userEvent.type(screen.getByRole('textbox', { name: 'Caption' }), 'Lab');
    await userEvent.click(screen.getByRole('checkbox', { name: 'Note' }));
    expect(latest).toEqual({ caption: 'Lab', columns: [{ name: 'Name', kind: 'text', shown: true }, { name: 'Note', kind: 'text', shown: false }], rows: [['A', 'x']] });

    await userEvent.click(screen.getByRole('button', { name: 'Import another file (replaces the data)' }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.upload(within(dialog).getByLabelText('Choose a spreadsheet file'), csv('City\nChennai\n'));
    await within(dialog).findByText('City: text');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Use this table' }));
    await waitFor(() => expect(latest?.columns.map((c) => c.name)).toEqual(['City']));
    expect(latest?.caption).toBe('Lab');
  });
});
