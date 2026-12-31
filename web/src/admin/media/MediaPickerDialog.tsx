import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import Stack from '@mui/material/Stack';
import type { Media, MediaKind } from '../api/types';
import MediaGrid from './MediaGrid';
import UploadArea from './UploadButton';

const TITLES: Record<MediaKind, string> = { IMAGE: 'Insert an image', VIDEO: 'Choose a video', DOCUMENT: 'Choose a document' };

/**
 * Choose a file of one kind from the library, or upload one and use it at once. Images by default; a video section
 * asks for videos (layout spec, Requirement 12.6).
 */
export default function MediaPickerDialog({ open, onClose, onPick, kind = 'IMAGE' }: { open: boolean; onClose: () => void; onPick: (m: Media) => void; kind?: MediaKind }) {
  return (
    <Dialog open={open} onClose={onClose} maxWidth="lg" fullWidth aria-labelledby="picker-title">
      <DialogTitle id="picker-title">{TITLES[kind]}</DialogTitle>
      <DialogContent>
        {open && (
          <Stack spacing={2} sx={{ pt: 1 }}>
            <UploadArea onUploaded={(m) => (m.kind ?? 'IMAGE') === kind && onPick(m)} kinds={[kind]} />
            <MediaGrid onOpen={onPick} kind={kind} />
          </Stack>
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
      </DialogActions>
    </Dialog>
  );
}
