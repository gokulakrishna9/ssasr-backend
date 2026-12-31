import { useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormGroup from '@mui/material/FormGroup';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import type { ComponentFormProps } from '../../cms/components/registry';
import type { DataTableConfig } from '../../cms/components/table/types';
import ImportSheetDialog from '../importers/ImportSheetDialog';

/**
 * The editor of a DATA_TABLE section (layout spec, Requirements 13.1 to 13.6): import the data from Excel or CSV, set
 * a caption, and choose which columns visitors see. Importing again replaces the data and keeps the caption.
 */
export default function DataTableForm({ value, onChange, idPrefix }: ComponentFormProps<DataTableConfig>) {
  const [importing, setImporting] = useState(false);
  const [dropped, setDropped] = useState<string[]>([]);
  const columns = value.columns ?? [];
  const hasData = columns.length > 0;
  return (
    <Stack spacing={2} data-component-form="DATA_TABLE">
      <Box>
        <Button variant={hasData ? 'text' : 'contained'} onClick={() => setImporting(true)}>
          {hasData ? 'Import another file (replaces the data)' : 'Import Excel or CSV'}
        </Button>
      </Box>
      {dropped.length > 0 && <Alert severity="info" onClose={() => setDropped([])}>Not imported: {dropped.join('. ')}.</Alert>}
      {hasData ? (
        <>
          <Typography variant="body2">
            {value.rows.length} rows, {columns.length} columns.
          </Typography>
          <TextField id={`${idPrefix}-caption`} label="Caption" size="small" value={value.caption ?? ''} onChange={(e) => onChange({ ...value, caption: e.target.value })} inputProps={{ maxLength: 300 }} helperText="Optional. Shown above the table and read out as its name." />
          <Box component="fieldset" sx={{ border: 1, borderColor: 'divider', borderRadius: 1, px: 2, pb: 1 }}>
            <Typography component="legend" variant="body2" sx={{ px: 0.5 }}>
              Columns visitors see
            </Typography>
            <FormGroup row>
              {columns.map((c, i) => (
                <FormControlLabel
                  key={i}
                  control={<Checkbox checked={c.shown} onChange={(e) => onChange({ ...value, columns: columns.map((old, j) => (j === i ? { ...old, shown: e.target.checked } : old)) })} />}
                  label={c.name}
                />
              ))}
            </FormGroup>
          </Box>
        </>
      ) : (
        <Typography variant="body2" color="text.secondary">
          No data yet. The file is read in this browser and is not uploaded.
        </Typography>
      )}
      <ImportSheetDialog
        open={importing}
        onClose={() => setImporting(false)}
        onImported={(table) => {
          setImporting(false);
          setDropped(table.dropped);
          onChange({ ...table.config, ...(value.caption ? { caption: value.caption } : {}) });
        }}
      />
    </Stack>
  );
}
