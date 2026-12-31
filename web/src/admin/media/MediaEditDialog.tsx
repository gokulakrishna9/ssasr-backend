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
import DescriptionOutlined from '@mui/icons-material/DescriptionOutlined';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { deleteMedia, getMedia, setCopyright, setMediaKey, updateMedia } from '../api/endpoints';
import { fetchImage } from '../api/http';
import type { Media } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import { fieldErrorsOf, isStale, messageOf } from '../common/errors';
import useAuthedImage from '../common/useAuthedImage';
import MediaPickerDialog from './MediaPickerDialog';
import { sizeLabel } from './MediaThumb';

type Form = { altText: string; caption: string; credit: string; copyrightNote: string; title: string; description: string; posterMediaId: number | null };

const formOf = (m: Media): Form => ({
  altText: m.altText ?? '',
  caption: m.caption ?? '',
  credit: m.credit ?? '',
  copyrightNote: m.copyrightNote ?? '',
  title: m.title ?? '',
  description: m.description ?? '',
  posterMediaId: m.posterMediaId ?? null,
});

/** The poster of a video: a small picture of the chosen image. */
function PosterPreview({ mediaId }: { mediaId: number }) {
  const poster = useQuery({ queryKey: ['media', mediaId], queryFn: () => getMedia(mediaId) });
  const src = useAuthedImage(poster.data?.adminUrl);
  return src ? <Box component="img" src={src} alt={poster.data?.altText ?? ''} sx={{ width: 120, height: 68, objectFit: 'cover', borderRadius: 1, display: 'block' }} /> : null;
}

/** A video: the public file once cleared; before that, only when asked for, because it is downloaded with the sign-in. */
function VideoPreview({ media }: { media: Media }) {
  const [blob, setBlob] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [failed, setFailed] = useState(false);
  useEffect(() => () => {
    if (blob) URL.revokeObjectURL(blob);
  }, [blob]);
  const src = media.url ?? blob;
  if (src) return <Box component="video" controls src={src} aria-label={media.title || 'Video'} sx={{ width: '100%', display: 'block', bgcolor: 'common.black' }} />;
  return (
    <Box sx={{ aspectRatio: '16 / 9', bgcolor: 'grey.100', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', gap: 1, p: 2, textAlign: 'center' }}>
      <Typography variant="body2">Not cleared, so the video is only played here after it is downloaded ({sizeLabel(media.sizeBytes)}).</Typography>
      <Button
        disabled={loading}
        onClick={() => {
          setLoading(true);
          fetchImage(media.adminUrl).then(setBlob, () => setFailed(true)).finally(() => setLoading(false));
        }}
      >
        {loading ? 'Loading...' : 'Play here'}
      </Button>
      {failed && <Typography variant="body2" color="error">The video could not be loaded.</Typography>}
    </Box>
  );
}

/**
 * Describe a file; an ADMIN also clears it for visitors, gives it a key, or deletes it (Requirement 9.6; layout spec,
 * Requirements 12.4, 12.8 and 13.18). An image has alt text and a caption; a video or document has a title (needed
 * before publishing) and a description; a video may have a poster image.
 */
export default function MediaEditDialog({ media, onClose }: { media: Media | null; onClose: () => void }) {
  const { isAdmin } = useAuth();
  const queryClient = useQueryClient();
  const [form, setForm] = useState<Form>(formOf({} as Media));
  const [key, setKey] = useState('');
  const [current, setCurrent] = useState<Media | null>(media);
  const [error, setError] = useState<unknown>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [pickingPoster, setPickingPoster] = useState(false);
  const kind = current?.kind ?? 'IMAGE';
  const image = kind === 'IMAGE';
  const src = useAuthedImage(image ? current?.adminUrl : null);
  const noun = image ? 'image' : kind === 'VIDEO' ? 'video' : 'document';

  useEffect(() => {
    setCurrent(media);
    setError(null);
    if (media) {
      setForm(formOf(media));
      setKey(media.key ?? '');
    }
  }, [media]);

  const refresh = async (m: Media) => {
    setCurrent(m);
    queryClient.setQueryData(['media', m.id], m);
    await queryClient.invalidateQueries({ queryKey: ['media-list'] });
  };
  const save = useMutation({
    // every field is sent: the server replaces them all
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
  const saveKey = useMutation({
    mutationFn: () => setMediaKey(current!.id, { version: current!.version, key: key.trim() || null }),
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
  const field = (name: Exclude<keyof Form, 'posterMediaId'>, label: string, max: number, help?: string) => (
    <TextField
      label={label}
      value={form[name]}
      onChange={(e) => setForm({ ...form, [name]: e.target.value })}
      fullWidth
      multiline={max > 300}
      inputProps={{ maxLength: max }}
      error={Boolean(fields[name])}
      helperText={fields[name] ?? help ?? ' '}
    />
  );

  return (
    <Dialog open={media !== null} onClose={onClose} maxWidth="md" fullWidth aria-labelledby="media-title">
      <DialogTitle id="media-title">{current?.originalName ?? `${noun[0].toUpperCase()}${noun.slice(1)} ${current?.id ?? ''}`}</DialogTitle>
      <DialogContent>
        {current && (
          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, gap: 3, pt: 1 }}>
            <Box>
              {image && src && <Box component="img" src={src} alt={form.altText} sx={{ maxWidth: '100%', maxHeight: 360, display: 'block', mx: 'auto' }} />}
              {kind === 'VIDEO' && <VideoPreview media={current} />}
              {kind === 'DOCUMENT' && (
                <Box sx={{ aspectRatio: '4 / 3', bgcolor: 'grey.100', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'text.secondary' }}>
                  <DescriptionOutlined sx={{ fontSize: 72 }} aria-hidden />
                </Box>
              )}
              <Typography variant="caption" color="text.secondary" component="p" sx={{ mt: 1 }}>
                {current.contentType}
                {current.width && current.height ? `, ${current.width} x ${current.height}` : ''}, {sizeLabel(current.sizeBytes)}. Uploaded {new Date(current.createdAt).toLocaleDateString()}.
              </Typography>
            </Box>
            <Stack spacing={1}>
              {error !== null && (
                <Alert severity={isStale(error) ? 'warning' : 'error'}>
                  {isStale(error) ? `Someone else changed this ${noun}. Close the dialog and open it again to see their version.` : messageOf(error)}
                </Alert>
              )}
              {image ? (
                <>
                  {field('altText', 'Alt text', 300, 'Describes the image for people who cannot see it. Needed before a page with it can be published.')}
                  {field('caption', 'Caption', 500)}
                </>
              ) : (
                <>
                  {field('title', 'Title', 200, `The name of the ${noun}, also read out by screen readers. Needed before a page with it can be published.`)}
                  {field('description', 'Description', 1000)}
                </>
              )}
              {kind === 'VIDEO' && (
                <Box>
                  <Typography variant="body2" sx={{ mb: 0.5 }}>
                    Poster (the picture shown before the video plays)
                  </Typography>
                  <Stack direction="row" spacing={1} alignItems="center">
                    {form.posterMediaId !== null && <PosterPreview mediaId={form.posterMediaId} />}
                    <Button size="small" onClick={() => setPickingPoster(true)}>
                      {form.posterMediaId === null ? 'Choose a poster' : 'Change'}
                    </Button>
                    {form.posterMediaId !== null && (
                      <Button size="small" onClick={() => setForm({ ...form, posterMediaId: null })}>
                        Remove
                      </Button>
                    )}
                  </Stack>
                  {fields.posterMediaId && <Typography variant="caption" color="error">{fields.posterMediaId}</Typography>}
                </Box>
              )}
              {field('credit', 'Credit', 200)}
              {field('copyrightNote', 'Copyright note', 500, `Who owns the ${noun} and what permission SSASR has.`)}
              <Box sx={{ p: 1.5, border: 2, borderColor: current.copyrightCleared ? 'success.main' : 'warning.main', borderRadius: 1 }}>
                {isAdmin ? (
                  <FormControlLabel
                    control={<Switch checked={current.copyrightCleared} onChange={(e) => clear.mutate(e.target.checked)} disabled={clear.isPending} />}
                    label={current.copyrightCleared ? `Copyright cleared: visitors see this ${noun}` : 'Not cleared: hidden from visitors'}
                  />
                ) : (
                  <Typography variant="body2">
                    {current.copyrightCleared ? `Copyright cleared: visitors see this ${noun}.` : 'Not cleared: hidden from visitors until an admin clears it.'}
                  </Typography>
                )}
              </Box>
              {isAdmin ? (
                <Stack direction="row" spacing={1} alignItems="flex-start">
                  <TextField
                    label="Key"
                    size="small"
                    value={key}
                    onChange={(e) => setKey(e.target.value)}
                    inputProps={{ maxLength: 60 }}
                    error={Boolean(fields.key)}
                    helperText={fields.key ?? 'Optional. Built-in pages find a file by its key; the lab tour video is "lab-tour".'}
                    sx={{ flex: 1 }}
                  />
                  <Button onClick={() => saveKey.mutate()} disabled={saveKey.isPending || key.trim() === (current.key ?? '')}>
                    Set key
                  </Button>
                </Stack>
              ) : (
                current.key && <Typography variant="body2">Key: {current.key}</Typography>
              )}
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
      <MediaPickerDialog
        open={pickingPoster}
        onClose={() => setPickingPoster(false)}
        onPick={(m) => {
          setPickingPoster(false);
          setForm((f) => ({ ...f, posterMediaId: m.id }));
        }}
      />
      <ConfirmDialog open={confirmDelete} title={`Delete this ${noun}?`} confirmLabel="Delete" danger busy={remove.isPending} onConfirm={() => remove.mutate()} onClose={() => setConfirmDelete(false)}>
        The {noun} and its file are removed. A file that a section uses cannot be deleted; remove it from the section first.
      </ConfirmDialog>
    </Dialog>
  );
}
