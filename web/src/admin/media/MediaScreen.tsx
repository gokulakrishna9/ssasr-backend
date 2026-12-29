import { useState } from 'react';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import type { Media } from '../api/types';
import MediaEditDialog from './MediaEditDialog';
import MediaGrid from './MediaGrid';
import UploadArea from './UploadButton';

export default function MediaScreen() {
  const [open, setOpen] = useState<Media | null>(null);
  return (
    <Stack spacing={3}>
      <Typography variant="h4" component="h1">
        Media
      </Typography>
      <UploadArea onUploaded={(m) => setOpen(m)} />
      <MediaGrid onOpen={setOpen} />
      <MediaEditDialog media={open} onClose={() => setOpen(null)} />
    </Stack>
  );
}