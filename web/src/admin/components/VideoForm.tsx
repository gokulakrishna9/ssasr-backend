import { useState } from 'react';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import FormControlLabel from '@mui/material/FormControlLabel';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import Typography from '@mui/material/Typography';
import MovieOutlined from '@mui/icons-material/MovieOutlined';
import { useQuery } from '@tanstack/react-query';
import type { ComponentFormProps } from '../../cms/components/registry';
import type { StoredVideoConfig } from '../../cms/components/video/VideoRenderer';
import { getMedia } from '../api/endpoints';
import MediaPickerDialog from '../media/MediaPickerDialog';
import { sizeLabel } from '../media/MediaThumb';

function ChosenVideo({ mediaId }: { mediaId: number }) {
  const media = useQuery({ queryKey: ['media', mediaId], queryFn: () => getMedia(mediaId) });
  const m = media.data;
  return (
    <Paper variant="outlined" sx={{ p: 1.5, display: 'flex', gap: 1.5, alignItems: 'center' }}>
      <MovieOutlined color="action" aria-hidden />
      <Box sx={{ minWidth: 0 }}>
        <Typography variant="body2" noWrap>
          {m ? m.title || m.originalName || `Video ${mediaId}` : `Video ${mediaId}`}
        </Typography>
        {m && (
          <Typography variant="caption" color="text.secondary" component="p">
            {m.contentType}, {sizeLabel(m.sizeBytes)}
          </Typography>
        )}
        {m && !m.copyrightCleared && (
          <Typography variant="caption" color="warning.dark" component="p">
            Not cleared: visitors see "Video missing" until an admin clears it.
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

/**
 * The editor of a video section (layout spec, Requirement 12.6): one video of the media library, and whether it
 * starts by itself (always without sound) and plays again at the end.
 */
export default function VideoForm({ value, onChange }: ComponentFormProps<StoredVideoConfig>) {
  const [picking, setPicking] = useState(false);
  return (
    <Stack spacing={2} data-component-form="VIDEO">
      {typeof value.video === 'number' ? (
        <ChosenVideo mediaId={value.video} />
      ) : (
        <Typography variant="body2" color="text.secondary">
          Choose a video of the media library.
        </Typography>
      )}
      <Box>
        <Button onClick={() => setPicking(true)}>{typeof value.video === 'number' ? 'Choose another video' : 'Choose a video'}</Button>
      </Box>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
        <FormControlLabel control={<Switch checked={value.autoplay} onChange={(e) => onChange({ ...value, autoplay: e.target.checked })} />} label="Start by itself, without sound" />
        <FormControlLabel control={<Switch checked={value.loop} onChange={(e) => onChange({ ...value, loop: e.target.checked })} />} label="Play again at the end" />
      </Stack>
      <MediaPickerDialog
        open={picking}
        kind="VIDEO"
        onClose={() => setPicking(false)}
        onPick={(m) => {
          setPicking(false);
          onChange({ ...value, video: m.id });
        }}
      />
    </Stack>
  );
}
