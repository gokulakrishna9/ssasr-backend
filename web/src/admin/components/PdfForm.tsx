import { useState } from 'react';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import DescriptionOutlined from '@mui/icons-material/DescriptionOutlined';
import { useQuery } from '@tanstack/react-query';
import type { ComponentFormProps } from '../../cms/components/registry';
import { PDF_HEIGHTS } from '../../cms/components/pdf/types';
import type { PdfHeight, StoredPdfConfig } from '../../cms/components/pdf/types';
import { getMedia } from '../api/endpoints';
import MediaPickerDialog from '../media/MediaPickerDialog';
import { sizeLabel } from '../media/MediaThumb';

const HEIGHT_LABELS: Record<PdfHeight, string> = { SHORT: 'Short', MEDIUM: 'Medium', TALL: 'Tall' };

function ChosenDocument({ mediaId }: { mediaId: number }) {
  const media = useQuery({ queryKey: ['media', mediaId], queryFn: () => getMedia(mediaId) });
  const m = media.data;
  return (
    <Paper variant="outlined" sx={{ p: 1.5, display: 'flex', gap: 1.5, alignItems: 'center' }}>
      <DescriptionOutlined color="action" aria-hidden />
      <Box sx={{ minWidth: 0 }}>
        <Typography variant="body2" noWrap>
          {m ? m.title || m.originalName || `Document ${mediaId}` : `Document ${mediaId}`}
        </Typography>
        {m && (
          <Typography variant="caption" color="text.secondary" component="p">
            PDF, {sizeLabel(m.sizeBytes)}
          </Typography>
        )}
        {m && !m.copyrightCleared && (
          <Typography variant="caption" color="warning.dark" component="p">
            Not cleared: visitors see "Document missing" until an admin clears it.
          </Typography>
        )}
        {m && !m.title && (
          <Typography variant="caption" color="error" component="p">
            No title: the page cannot be published. Give it one in the media library.
          </Typography>
        )}
      </Box>
    </Paper>
  );
}

/** The editor of a PDF section (layout spec, Requirement 13.15): one document of the media library and the viewer's height. */
export default function PdfForm({ value, onChange, idPrefix }: ComponentFormProps<StoredPdfConfig>) {
  const [picking, setPicking] = useState(false);
  return (
    <Stack spacing={2} data-component-form="PDF">
      {typeof value.document === 'number' ? (
        <ChosenDocument mediaId={value.document} />
      ) : (
        <Typography variant="body2" color="text.secondary">
          Choose a PDF document of the media library.
        </Typography>
      )}
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} alignItems={{ sm: 'center' }}>
        <Button onClick={() => setPicking(true)}>{typeof value.document === 'number' ? 'Choose another document' : 'Choose a document'}</Button>
        <TextField select id={`${idPrefix}-height`} label="Viewer height" size="small" value={value.height} onChange={(e) => onChange({ ...value, height: e.target.value as PdfHeight })} sx={{ minWidth: 200 }}>
          {(Object.keys(PDF_HEIGHTS) as PdfHeight[]).map((h) => (
            <MenuItem key={h} value={h}>
              {HEIGHT_LABELS[h]} ({PDF_HEIGHTS[h]} px)
            </MenuItem>
          ))}
        </TextField>
      </Stack>
      <MediaPickerDialog
        open={picking}
        kind="DOCUMENT"
        onClose={() => setPicking(false)}
        onPick={(m) => {
          setPicking(false);
          onChange({ ...value, document: m.id });
        }}
      />
    </Stack>
  );
}
