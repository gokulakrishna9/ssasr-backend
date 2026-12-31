import { useMemo, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Chip from '@mui/material/Chip';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import MenuItem from '@mui/material/MenuItem';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import DataTableRenderer from '../../cms/components/table/DataTableRenderer';
import type { DataTableConfig } from '../../cms/components/table/types';
import { SheetImportError, readSpreadsheet, toTableData } from './sheet';
import type { ImportedTable, SpreadsheetSource } from './sheet';

const KIND_NAMES = { text: 'text', number: 'numbers', date: 'dates', boolean: 'yes/no' } as const;
const PREVIEW_ROWS = 10;

/**
 * Import a sheet of an Excel workbook or a CSV file as a table (layout spec, Requirements 13.1 to 13.4). The file is
 * read in the browser and not sent anywhere. The Editor chooses the sheet and whether the first row names the columns,
 * sees the table, the kind of each column and what was not imported, and then uses it.
 */
export default function ImportSheetDialog({ open, onClose, onImported }: { open: boolean; onClose: () => void; onImported: (table: ImportedTable) => void }) {
  const [source, setSource] = useState<SpreadsheetSource | null>(null);
  const [sheet, setSheet] = useState(0);
  const [headerRow, setHeaderRow] = useState(true);
  const [readError, setReadError] = useState<string | null>(null);
  const [reading, setReading] = useState(false);

  const result = useMemo((): { table: ImportedTable | null; error: string | null } => {
    if (!source) return { table: null, error: null };
    try {
      return { table: toTableData(source.sheets[sheet]?.rows ?? [], { headerRow, format: source.format }), error: null };
    } catch (e) {
      return { table: null, error: e instanceof SheetImportError ? e.message : 'The sheet cannot be imported.' };
    }
  }, [source, sheet, headerRow]);

  const choose = async (file: File | undefined) => {
    if (!file) return;
    setReading(true);
    setReadError(null);
    setSource(null);
    try {
      const read = await readSpreadsheet(file);
      setSource(read);
      setSheet(0);
    } catch (e) {
      setReadError(e instanceof SheetImportError ? e.message : 'The file cannot be read.');
    } finally {
      setReading(false);
    }
  };
  const preview: DataTableConfig | null = result.table ? { ...result.table.config, rows: result.table.config.rows.slice(0, PREVIEW_ROWS) } : null;

  return (
    <Dialog open={open} onClose={onClose} maxWidth="lg" fullWidth aria-labelledby="import-sheet-title">
      <DialogTitle id="import-sheet-title">Import a table from Excel or CSV</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            The file is read in this browser and is not uploaded. Only the table is saved with the section.
          </Typography>
          <Box>
            <Button variant="outlined" component="label" disabled={reading}>
              {reading ? 'Reading...' : 'Choose an .xlsx or .csv file'}
              <input type="file" hidden accept=".xlsx,.csv,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" aria-label="Choose a spreadsheet file" onChange={(e) => void choose(e.target.files?.[0]).then(() => (e.target.value = ''))} />
            </Button>
          </Box>
          {readError && <Alert severity="error">{readError}</Alert>}
          {source && (
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} alignItems={{ sm: 'center' }}>
              {source.sheets.length > 1 && (
                <TextField select label="Sheet" size="small" value={sheet} onChange={(e) => setSheet(Number(e.target.value))} sx={{ minWidth: 200 }}>
                  {source.sheets.map((s, i) => (
                    <MenuItem key={s.name} value={i}>
                      {s.name}
                    </MenuItem>
                  ))}
                </TextField>
              )}
              <FormControlLabel control={<Checkbox checked={headerRow} onChange={(e) => setHeaderRow(e.target.checked)} />} label="The first row holds the column names" />
            </Stack>
          )}
          {result.error && <Alert severity="error">{result.error}</Alert>}
          {result.table && preview && (
            <>
              <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap" aria-label="Column kinds">
                {result.table.config.columns.map((c, i) => (
                  <Chip key={i} size="small" label={`${c.name}: ${KIND_NAMES[c.kind]}`} />
                ))}
              </Stack>
              <Typography variant="body2">
                {result.table.config.rows.length} rows{result.table.config.rows.length > PREVIEW_ROWS ? `; the first ${PREVIEW_ROWS} are shown` : ''}.
              </Typography>
              <DataTableRenderer config={preview} label="Imported table" />
              {result.table.dropped.length > 0 && (
                <Alert severity="info">
                  Not imported: {result.table.dropped.join('. ')}.
                </Alert>
              )}
            </>
          )}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" disabled={!result.table} onClick={() => result.table && onImported(result.table)}>
          Use this table
        </Button>
      </DialogActions>
    </Dialog>
  );
}
