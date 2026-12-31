import { useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import Radio from '@mui/material/Radio';
import RadioGroup from '@mui/material/RadioGroup';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import RichText from '../../cms/richtext/RichText';
import { uploadMedia } from '../api/endpoints';
import type { Media } from '../api/types';
import { fieldErrorsOf, messageOf } from '../common/errors';
import { IMAGE_MAX_BYTES, IMAGE_TYPES, WordImportError, convertWord } from './word';
import type { WordImport, WordPart } from './word';

/** Replace or append go into the Section's editor as unsaved text; split creates one Section per Word heading 1. */
export type WordMode = 'replace' | 'append' | 'split' | 'single';

export interface WordResult {
  mode: WordMode;
  imported: WordImport;
  /** Images of the document, now uncleared images of the library, for the Editor to place by hand. */
  uploaded: Media[];
  /** Images that were not uploaded, with the reason. */
  skipped: string[];
}

const MODE_LABELS: Record<WordMode, string> = {
  replace: "Replace this section's text",
  append: 'Add it at the end of this section',
  split: 'One new section per Word heading 1 (the heading becomes the section heading)',
  single: 'One new section',
};

/** Uploads the document's images one by one (Requirement 13.9): new uncleared images, never placed in the text. */
async function uploadImages(images: WordImport['images']): Promise<{ uploaded: Media[]; skipped: string[] }> {
  const uploaded: Media[] = [];
  const skipped: string[] = [];
  for (const [i, image] of images.entries()) {
    const n = i + 1;
    const ext = IMAGE_TYPES[image.contentType];
    if (!ext) {
      skipped.push(`Image ${n} (${image.contentType}): a format the media library does not take`);
      continue;
    }
    if (image.bytes.byteLength > IMAGE_MAX_BYTES) {
      skipped.push(`Image ${n}: larger than 5 MB`);
      continue;
    }
    try {
      uploaded.push(await uploadMedia(new File([image.bytes], `word-image-${n}.${ext}`, { type: image.contentType })));
    } catch (e) {
      skipped.push(`Image ${n}: ${fieldErrorsOf(e).file ?? messageOf(e)}`);
    }
  }
  return { uploaded, skipped };
}

function partsSummary(parts: WordPart[]): string {
  const named = parts.filter((p) => p.heading).map((p) => `"${p.heading}"`);
  return `${parts.length} section${parts.length === 1 ? '' : 's'}${named.length ? `: ${named.slice(0, 6).join(', ')}${named.length > 6 ? ', ...' : ''}` : ''}`;
}

/**
 * Import a Word document (layout spec, Requirements 13.7 to 13.10). The document is converted in this browser and not
 * uploaded; its images are uploaded to the media library as uncleared images. `modes` are the choices: in a Section,
 * replace, append or split; for new Sections, one or one per heading 1.
 */
export default function ImportWordDialog({ open, modes, onClose, onImported, busy = false, error }: {
  open: boolean;
  modes: WordMode[];
  onClose: () => void;
  onImported: (result: WordResult) => void;
  /** The caller is creating the sections. */
  busy?: boolean;
  /** What the caller's save answered, if it failed. */
  error?: string | null;
}) {
  const [imported, setImported] = useState<WordImport | null>(null);
  const [mode, setMode] = useState<WordMode>(modes[0]);
  const [reading, setReading] = useState(false);
  const [readError, setReadError] = useState<string | null>(null);

  const choose = async (file: File | undefined) => {
    if (!file) return;
    setReading(true);
    setReadError(null);
    setImported(null);
    try {
      setImported(await convertWord(file));
    } catch (e) {
      setReadError(e instanceof WordImportError ? e.message : 'The file cannot be read as a Word document.');
    } finally {
      setReading(false);
    }
  };
  const use = async () => {
    if (!imported) return;
    setReading(true);
    const images = await uploadImages(imported.images);
    setReading(false);
    onImported({ mode, imported, ...images });
  };
  const creates = mode === 'split' || mode === 'single';

  return (
    <Dialog open={open} onClose={onClose} maxWidth="md" fullWidth aria-labelledby="import-word-title">
      <DialogTitle id="import-word-title">Import a Word document</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            The document is converted in this browser and is not uploaded. Its pictures go to the media library as new images that visitors do not see until an admin clears them; place them yourself with the image button.
          </Typography>
          <Box>
            <Button variant="outlined" component="label" disabled={reading || busy}>
              {reading && !imported ? 'Converting...' : 'Choose a .docx file'}
              <input type="file" hidden accept=".docx,application/vnd.openxmlformats-officedocument.wordprocessingml.document" aria-label="Choose a Word file" onChange={(e) => void choose(e.target.files?.[0]).then(() => (e.target.value = ''))} />
            </Button>
          </Box>
          {readError && <Alert severity="error">{readError}</Alert>}
          {imported && (
            <>
              <RadioGroup value={mode} onChange={(e) => setMode(e.target.value as WordMode)} aria-label="How to use the text">
                {modes.map((m) => (
                  <FormControlLabel key={m} value={m} control={<Radio />} label={MODE_LABELS[m]} />
                ))}
              </RadioGroup>
              {mode === 'split' && <Typography variant="body2">{partsSummary(imported.parts)}.</Typography>}
              <Box sx={{ border: 1, borderColor: 'divider', borderRadius: 1, p: 2, maxHeight: 320, overflow: 'auto' }} aria-label="Converted text" role="region" tabIndex={0}>
                <RichText doc={imported.doc} />
              </Box>
              {imported.images.length > 0 && (
                <Typography variant="body2">
                  {imported.images.length} picture{imported.images.length === 1 ? '' : 's'} will be uploaded to the media library and not placed in the text.
                </Typography>
              )}
              <Alert severity="info">Not imported: {imported.dropped.join('. ')}.</Alert>
              {!creates && <Typography variant="body2" color="text.secondary">The text goes into the section's editor. Nothing is saved until you press Save section.</Typography>}
            </>
          )}
          {error && <Alert severity="error">{error}</Alert>}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" disabled={!imported || reading || busy} onClick={() => void use()}>
          {reading && imported ? 'Uploading pictures...' : creates ? (mode === 'split' && imported ? `Add ${imported.parts.length} section${imported.parts.length === 1 ? '' : 's'}` : 'Add section') : 'Put the text in the editor'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
