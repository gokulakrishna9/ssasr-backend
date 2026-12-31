import { useRef, useState } from 'react';
import type { DragEvent } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Typography from '@mui/material/Typography';
import UploadIcon from '@mui/icons-material/Upload';
import { useQueryClient } from '@tanstack/react-query';
import { uploadMedia, uploadMediaFile } from '../api/endpoints';
import type { Media, MediaKind } from '../api/types';
import { fieldErrorsOf, messageOf } from '../common/errors';

export const IMAGE_TYPES = 'image/jpeg,image/png,image/gif,image/webp';
export const VIDEO_TYPES = 'video/mp4,video/webm,.mp4,.webm';
export const DOCUMENT_TYPES = 'application/pdf,.pdf';
/** Kept for callers of the image-only picker. */
export const ACCEPT = IMAGE_TYPES;
export const MAX_BYTES = 5 * 1024 * 1024;

const ACCEPTS: Record<MediaKind, string> = { IMAGE: IMAGE_TYPES, VIDEO: VIDEO_TYPES, DOCUMENT: DOCUMENT_TYPES };

/** Images go to the image upload; videos and PDF files to the streaming one. The server decides from the bytes. */
export function isImageFile(file: File): boolean {
  return file.type.startsWith('image/') || /\.(jpe?g|png|gif|webp)$/i.test(file.name);
}

function describe(kinds: MediaKind[]): { button: string; input: string; help: string } {
  if (kinds.length === 1 && kinds[0] === 'IMAGE') {
    return { button: 'Upload images', input: 'Choose image files', help: 'or drop JPEG, PNG, GIF or WebP files here (at most 5 MB each).' };
  }
  if (kinds.length === 1 && kinds[0] === 'VIDEO') {
    return { button: 'Upload a video', input: 'Choose video files', help: 'or drop MP4 or WebM files here.' };
  }
  if (kinds.length === 1 && kinds[0] === 'DOCUMENT') {
    return { button: 'Upload a PDF', input: 'Choose PDF files', help: 'or drop PDF files here.' };
  }
  return {
    button: 'Upload files',
    input: 'Choose files',
    help: 'or drop files here: JPEG, PNG, GIF or WebP images (at most 5 MB each), MP4 or WebM videos, and PDF documents.',
  };
}

/**
 * Upload by button or by dropping files on the area (layout spec, Requirement 13.18). Images are checked against
 * their 5 MB limit before sending; videos and documents show their progress, and the server applies their limits.
 */
export default function UploadArea({ onUploaded, kinds = ['IMAGE', 'VIDEO', 'DOCUMENT'] }: { onUploaded?: (m: Media) => void; kinds?: MediaKind[] }) {
  const input = useRef<HTMLInputElement>(null);
  const queryClient = useQueryClient();
  const [errors, setErrors] = useState<string[]>([]);
  const [over, setOver] = useState(false);
  const [busy, setBusy] = useState(false);
  const [progress, setProgress] = useState<{ name: string; fraction: number } | null>(null);
  const text = describe(kinds);
  const imagesOnly = kinds.length === 1 && kinds[0] === 'IMAGE';

  const send = async (files: FileList | File[]) => {
    const problems: string[] = [];
    setBusy(true);
    for (const file of Array.from(files)) {
      const image = isImageFile(file);
      if (image && !kinds.includes('IMAGE')) {
        problems.push(`${file.name}: choose a ${kinds.includes('VIDEO') ? 'video' : 'PDF document'} here.`);
        continue;
      }
      if (!image && imagesOnly) {
        problems.push(`${file.name}: only images can be inserted here.`);
        continue;
      }
      if (image && file.size > MAX_BYTES) {
        problems.push(`${file.name}: larger than 5 MB.`);
        continue;
      }
      try {
        let media: Media;
        if (image) {
          media = await uploadMedia(file);
        } else {
          setProgress({ name: file.name, fraction: 0 });
          media = await uploadMediaFile(file, (fraction) => setProgress({ name: file.name, fraction }));
        }
        onUploaded?.(media);
      } catch (e) {
        problems.push(`${file.name}: ${fieldErrorsOf(e).file ?? messageOf(e)}`);
      } finally {
        setProgress(null);
      }
    }
    setBusy(false);
    setErrors(problems);
    await queryClient.invalidateQueries({ queryKey: ['media-list'] });
  };
  const drop = (e: DragEvent) => {
    e.preventDefault();
    setOver(false);
    if (e.dataTransfer.files.length) void send(e.dataTransfer.files);
  };

  return (
    <Box>
      <Box
        onDragOver={(e) => {
          e.preventDefault();
          setOver(true);
        }}
        onDragLeave={() => setOver(false)}
        onDrop={drop}
        sx={{ border: 2, borderStyle: 'dashed', borderColor: over ? 'primary.main' : 'divider', borderRadius: 1, p: 2, display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap' }}
      >
        <Button variant="contained" startIcon={<UploadIcon />} onClick={() => input.current?.click()} disabled={busy}>
          {busy ? 'Uploading...' : text.button}
        </Button>
        <Typography variant="body2" color="text.secondary">
          {text.help} New files are not shown to visitors until an admin clears them.
        </Typography>
        <input
          ref={input}
          type="file"
          accept={kinds.map((k) => ACCEPTS[k]).join(',')}
          multiple
          hidden
          aria-label={text.input}
          onChange={(e) => e.target.files && void send(e.target.files).then(() => (e.target.value = ''))}
        />
      </Box>
      {progress && (
        <Box sx={{ mt: 1 }} role="status" aria-live="polite">
          <Typography variant="body2">
            Uploading {progress.name}: {Math.round(progress.fraction * 100)}%
          </Typography>
          <LinearProgress variant="determinate" value={Math.round(progress.fraction * 100)} aria-label={`Upload of ${progress.name}`} />
        </Box>
      )}
      {errors.map((m) => (
        <Alert key={m} severity="error" sx={{ mt: 1 }}>
          {m}
        </Alert>
      ))}
    </Box>
  );
}
