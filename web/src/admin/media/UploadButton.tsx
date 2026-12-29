import { useRef, useState } from 'react';
import type { DragEvent } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Typography from '@mui/material/Typography';
import UploadIcon from '@mui/icons-material/Upload';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { uploadMedia } from '../api/endpoints';
import type { Media } from '../api/types';
import { fieldErrorsOf, messageOf } from '../common/errors';

export const ACCEPT = 'image/jpeg,image/png,image/gif,image/webp';
export const MAX_BYTES = 5 * 1024 * 1024;

/** Upload by button or by dropping files on the area. The server decides the format from the bytes. */
export default function UploadArea({ onUploaded }: { onUploaded?: (m: Media) => void }) {
  const input = useRef<HTMLInputElement>(null);
  const queryClient = useQueryClient();
  const [errors, setErrors] = useState<string[]>([]);
  const [over, setOver] = useState(false);
  const upload = useMutation({ mutationFn: uploadMedia });

  const send = async (files: FileList | File[]) => {
    const problems: string[] = [];
    for (const file of Array.from(files)) {
      if (file.size > MAX_BYTES) {
        problems.push(`${file.name}: larger than 5 MB.`);
        continue;
      }
      try {
        const media = await upload.mutateAsync(file);
        onUploaded?.(media);
      } catch (e) {
        problems.push(`${file.name}: ${fieldErrorsOf(e).file ?? messageOf(e)}`);
      }
    }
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
        <Button variant="contained" startIcon={<UploadIcon />} onClick={() => input.current?.click()} disabled={upload.isPending}>
          {upload.isPending ? 'Uploading...' : 'Upload images'}
        </Button>
        <Typography variant="body2" color="text.secondary">
          or drop JPEG, PNG, GIF or WebP files here (at most 5 MB each). New images are not shown to visitors until an admin clears them.
        </Typography>
        <input ref={input} type="file" accept={ACCEPT} multiple hidden aria-label="Choose image files" onChange={(e) => e.target.files && void send(e.target.files).then(() => (e.target.value = ''))} />
      </Box>
      {errors.map((m) => (
        <Alert key={m} severity="error" sx={{ mt: 1 }}>
          {m}
        </Alert>
      ))}
    </Box>
  );
}