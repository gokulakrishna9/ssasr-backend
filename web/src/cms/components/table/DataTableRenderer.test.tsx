import { afterEach, describe, expect, it } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import DataTableRenderer, { formatCell } from './DataTableRenderer';
import type { DataTableConfig } from './types';

/** Layout spec, Requirement 13.6: a DATA_TABLE section on the website. */

afterEach(() => cleanup());

const config: DataTableConfig = {
  caption: 'Instruments',
  columns: [
    { name: 'Name', kind: 'text', shown: true },
    { name: 'Count', kind: 'number', shown: true },
    { name: 'Bought', kind: 'date', shown: true },
    { name: 'Working', kind: 'boolean', shown: true },
    { name: 'Internal note', kind: 'text', shown: false },
  ],
  rows: [
    ['Microscope', 1250000.5, '2024-03-07', true, 'secret'],
    ['Centrifuge', null, null, false, null],
  ],
};

describe('formatCell', () => {
  it('writes numbers and dates in Indian English, booleans as Yes or No, and nothing for empty cells', () => {
    expect(formatCell(1250000.5, 'number')).toBe('12,50,000.5');
    expect(formatCell('2024-03-07', 'date')).toBe('7 Mar 2024');
    expect(formatCell('not a date', 'date')).toBe('not a date');
    expect(formatCell(true, 'boolean')).toBe('Yes');
    expect(formatCell(false, 'boolean')).toBe('No');
    expect(formatCell(null, 'text')).toBe('');
    expect(formatCell('plain', 'text')).toBe('plain');
  });
});

describe('DataTableRenderer', () => {
  it('draws a table with column headers and the caption, inside a region the keyboard can scroll', () => {
    render(<DataTableRenderer config={config} />);
    const region = screen.getByRole('region', { name: 'Instruments' });
    expect(region).toHaveAttribute('tabindex', '0');
    const table = within(region).getByRole('table');
    expect(within(table).getByText('Instruments').tagName).toBe('CAPTION');
    const headers = within(table).getAllByRole('columnheader');
    expect(headers.map((h) => h.textContent)).toEqual(['Name', 'Count', 'Bought', 'Working']);
    headers.forEach((h) => expect(h).toHaveAttribute('scope', 'col'));
    const rows = within(table).getAllByRole('row').slice(1);
    expect(within(rows[0]).getAllByRole('cell').map((c) => c.textContent)).toEqual(['Microscope', '12,50,000.5', '7 Mar 2024', 'Yes']);
    expect(within(rows[1]).getAllByRole('cell').map((c) => c.textContent)).toEqual(['Centrifuge', '', '', 'No']);
  });

  it('leaves hidden columns out', () => {
    render(<DataTableRenderer config={config} />);
    expect(screen.queryByText('Internal note')).toBeNull();
    expect(screen.queryByText('secret')).toBeNull();
  });

  it('is named by the section label without a caption, and draws nothing without a shown column', () => {
    const { unmount } = render(<DataTableRenderer config={{ ...config, caption: undefined }} label="Our lab" />);
    expect(screen.getByRole('region', { name: 'Our lab' })).toBeInTheDocument();
    unmount();
    const { container } = render(<DataTableRenderer config={{ ...config, columns: config.columns.map((c) => ({ ...c, shown: false })) }} />);
    expect(container).toBeEmptyDOMElement();
  });
});
