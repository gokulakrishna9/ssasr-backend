import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import Stack from '@mui/material/Stack';
import type { Media } from '../api/types';
import MediaGrid from './MediaGrid';
import UploadArea from './UploadButton';

/** Choose an image from the library for a section, or upload one and use it at once. */
export default function MediaPickerDialog({ open, onClose, onPick }: { open: boolean; onClose: () => void; onPick: (m: Media) => void }) {
  return (
    <Dialog open={open} onClose={onClose} maxWidth="lg" fullWidth aria-labelledby="picker-title">
      <DialogTitle id="picker-title">Insert an image</DialogTitle>
      <DialogContent>
        {open && (
          <Stack spacing={2} sx={{ pt: 1 }}>
            <UploadArea onUploaded={onPick} />
            <MediaGrid onOpen={onPick} />
          </Stack>
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
      </DialogActions>
    </Dialog>
  );
}