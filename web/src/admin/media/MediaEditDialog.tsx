import { useEffect, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { deleteMedia, setCopyright, updateMedia } from '../api/endpoints';
import type { Media } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import { fieldErrorsOf, isStale, messageOf } from '../common/errors';
import useAuthedImage from '../common/useAuthedImage';

/** Describe an image; an ADMIN also clears it for visitors or deletes it (Requirement 9.6). */
export default function MediaEditDialog({ media, onClose }: { media: Media | null; onClose: () => void }) {
  const { isAdmin } = useAuth();
  const queryClient = useQueryClient();
  const [form, setForm] = useState({ altText: '', caption: '', credit: '', copyrightNote: '' });
  const [current, setCurrent] = useState<Media | null>(media);
  const [error, setError] = useState<unknown>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const src = useAuthedImage(current?.adminUrl);

  useEffect(() => {
    setCurrent(media);
    setError(null);
    if (media) setForm({ altText: media.altText ?? '', caption: media.caption ?? '', credit: media.credit ?? '', copyrightNote: media.copyrightNote ?? '' });
  }, [media]);

  const refresh = async (m: Media) => {
    setCurrent(m);
    queryClient.setQueryData(['media', m.id], m);
    await queryClient.invalidateQueries({ queryKey: ['media-list'] });
  };
  const save = useMutation({
    mutationFn: () => updateMedia(current!.id, { version: current!.version, ...form }),
    onSuccess: async (m) => {
      await refresh(m);
      onClose();
    },
    onError: setError,
  });
  const clear = useMutation({
    mutationFn: (cleared: boolean) => setCopyright(current!.id, { version: current!.version, cleared, note: form.copyrightNote }),
    onSuccess: refresh,
    onError: setError,
  });
  const remove = useMutation({
    mutationFn: () => deleteMedia(current!.id),
    onSuccess: async () => {
      setConfirmDelete(false);
      await queryClient.invalidateQueries({ queryKey: ['media-list'] });
      onClose();
    },
    onError: (e) => {
      setConfirmDelete(false);
      setError(e);
    },
  });

  const fields = fieldErrorsOf(error);
  const field = (key: keyof typeof form, label: string, max: number, help?: string) => (
    <TextField
      label={label}
      value={form[key]}
      onChange={(e) => setForm({ ...form, [key]: e.target.value })}
      fullWidth
      multiline={max > 300}
      inputProps={{ maxLength: max }}
      error={Boolean(fields[key])}
      helperText={fields[key] ?? help ?? ' '}
    />
  );

  return (
    <Dialog open={media !== null} onClose={onClose} maxWidth="md" fullWidth aria-labelledby="media-title">
      <DialogTitle id="media-title">{current?.originalName ?? `Image ${current?.id ?? ''}`}</DialogTitle>
      <DialogContent>
        {current && (
          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, gap: 3, pt: 1 }}>
            <Box>
              {src && <Box component="img" src={src} alt={form.altText} sx={{ maxWidth: '100%', maxHeight: 360, display: 'block', mx: 'auto' }} />}
              <Typography variant="caption" color="text.secondary" component="p" sx={{ mt: 1 }}>
                {current.contentType}, {current.width} x {current.height}, {Math.round(current.sizeBytes / 1024)} KB. Uploaded {new Date(current.createdAt).toLocaleDateString()}.
              </Typography>
            </Box>
            <Stack spacing={1}>
              {error !== null && (
                <Alert severity={isStale(error) ? 'warning' : 'error'}>
                  {isStale(error) ? 'Someone else changed this image. Close the dialog and open it again to see their version.' : messageOf(error)}
                </Alert>
              )}
              {field('altText', 'Alt text', 300, 'Describes the image for people who cannot see it. Needed before a page with it can be published.')}
              {field('caption', 'Caption', 500)}
              {field('credit', 'Credit', 200)}
              {field('copyrightNote', 'Copyright note', 500, 'Who owns the image and what permission SSASR has.')}
              <Box sx={{ p: 1.5, border: 2, borderColor: current.copyrightCleared ? 'success.main' : 'warning.main', borderRadius: 1 }}>
                {isAdmin ? (
                  <FormControlLabel
                    control={<Switch checked={current.copyrightCleared} onChange={(e) => clear.mutate(e.target.checked)} disabled={clear.isPending} />}
                    label={current.copyrightCleared ? 'Copyright cleared: visitors see this image' : 'Not cleared: hidden from visitors'}
                  />
                ) : (
                  <Typography variant="body2">
                    {current.copyrightCleared ? 'Copyright cleared: visitors see this image.' : 'Not cleared: hidden from visitors until an admin clears it.'}
                  </Typography>
                )}
              </Box>
            </Stack>
          </Box>
        )}
      </DialogContent>
      <DialogActions>
        {isAdmin && (
          <Button color="error" onClick={() => setConfirmDelete(true)} sx={{ mr: 'auto' }}>
            Delete
          </Button>
        )}
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={() => save.mutate()} disabled={save.isPending}>
          Save
        </Button>
      </DialogActions>
      <ConfirmDialog open={confirmDelete} title="Delete this image?" confirmLabel="Delete" danger busy={remove.isPending} onConfirm={() => remove.mutate()} onClose={() => setConfirmDelete(false)}>
        The image and its file are removed. An image that a section uses cannot be deleted; remove it from the section first.
      </ConfirmDialog>
    </Dialog>
  );
}