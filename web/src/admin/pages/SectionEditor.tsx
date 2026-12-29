import { useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import Accordion from '@mui/material/Accordion';
import AccordionDetails from '@mui/material/AccordionDetails';
import AccordionSummary from '@mui/material/AccordionSummary';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import FormControlLabel from '@mui/material/FormControlLabel';
import MenuItem from '@mui/material/MenuItem';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import { useMutation } from '@tanstack/react-query';
import { deleteSection, updateSection } from '../api/endpoints';
import type { ClaimWarning, SectionView } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import ConflictNotice from '../common/ConflictNotice';
import { fieldErrorsOf, isStale, messageOf } from '../common/errors';
import RichTextEditor from '../editor/RichTextEditor';
import { draftOf, plainText, sameDraft } from './drafts';
import type { SectionDraft } from './drafts';
import { fieldLabel } from './labels';

export interface SectionEditorProps {
  section: SectionView;
  hasCodeContent: boolean;
  /** Drag handle and up/down buttons, from the list. */
  orderControls: ReactNode;
  onDraft: (id: number, draft: SectionDraft | null) => void;
  /** After a save or a delete: reload the page. */
  onChanged: () => Promise<unknown>;
  defaultExpanded?: boolean;
}

/**
 * One section (Requirement 9.4): heading, visibility, placement, the body editor, and its own Save, which sends the
 * `version` it was loaded with (Requirement 6.6). A 409 keeps the Editor's text to copy from and offers a reload.
 */
export default function SectionEditor({ section, hasCodeContent, orderControls, onDraft, onChanged, defaultExpanded }: SectionEditorProps) {
  const { isAdmin } = useAuth();
  // Keyed by the version: a reload of the page returns new objects for every section, and that must not reset the
  // unsaved text of the sections that did not change.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const saved = useMemo(() => draftOf(section), [section.id, section.version]);
  const [draft, setDraft] = useState<SectionDraft>(saved);
  const [warnings, setWarnings] = useState<ClaimWarning[]>([]);
  const [conflictText, setConflictText] = useState<string | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  // the editor keeps its own content; a new key makes it start again from the draft (undo, or a newer version)
  const [editorKey, setEditorKey] = useState(0);
  const dirty = !sameDraft(draft, saved);

  // A newer version (after a save, or a reload after a conflict) replaces the draft.
  useEffect(() => {
    setDraft(saved);
    setEditorKey((k) => k + 1);
  }, [saved]);

  useEffect(() => {
    onDraft(section.id, dirty ? draft : null);
  }, [dirty, draft, onDraft, section.id]);
  useEffect(() => () => onDraft(section.id, null), [onDraft, section.id]);

  const save = useMutation({
    mutationFn: () =>
      updateSection(section.id, { version: section.version, placement: draft.placement, heading: draft.heading.trim() || null, body: draft.body, visible: draft.visible }),
    onSuccess: async (c) => {
      setWarnings(c.warnings);
      await onChanged();
    },
    onError: (e) => {
      if (isStale(e)) setConflictText(`${draft.heading}\n\n${plainText(draft.body)}`.trim());
    },
  });
  const remove = useMutation({ mutationFn: () => deleteSection(section.id), onSuccess: () => onChanged() });
  const fields = fieldErrorsOf(save.error);
  const bodyError = Object.entries(fields).find(([k]) => k === 'body' || k.startsWith('body/'));
  const title = draft.heading.trim() || plainText(draft.body).trim().slice(0, 80) || '(empty section)';

  return (
    <Accordion defaultExpanded={defaultExpanded} disableGutters variant="outlined" TransitionProps={{ unmountOnExit: true }}>
      <AccordionSummary expandIcon={<ExpandMoreIcon />} aria-controls={`section-${section.id}-content`} id={`section-${section.id}-header`}>
        <Stack direction="row" spacing={1} alignItems="center" sx={{ width: '100%', minWidth: 0 }}>
          {orderControls}
          <Typography noWrap sx={{ flex: 1, minWidth: 0, fontWeight: draft.heading ? 600 : 400 }}>
            {title}
          </Typography>
          {!draft.visible && <Chip size="small" label="Hidden" />}
          {dirty && <Chip size="small" color="warning" label="Not saved" />}
        </Stack>
      </AccordionSummary>
      <AccordionDetails id={`section-${section.id}-content`}>
        <Stack spacing={2}>
          {conflictText !== null && (
            <ConflictNotice
              yourText={conflictText}
              onDismiss={() => setConflictText(null)}
              onReload={() => {
                setConflictText(null);
                save.reset();
                void onChanged();
              }}
            />
          )}
          {save.isError && !isStale(save.error) && !Object.keys(fields).length && <Alert severity="error">{messageOf(save.error)}</Alert>}
          {remove.isError && <Alert severity="error">{messageOf(remove.error)}</Alert>}
          {warnings.length > 0 && (
            <Alert severity="info" onClose={() => setWarnings([])}>
              Saved. This section uses terms that need documented evidence: {warnings.map((w) => `"${w.term}" in ${fieldLabel[w.field] ?? w.field}`).join(', ')}. Publishing the page will ask for confirmation.
            </Alert>
          )}
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems={{ md: 'center' }}>
            <TextField label="Heading" value={draft.heading} onChange={(e) => setDraft({ ...draft, heading: e.target.value })} inputProps={{ maxLength: 200 }} sx={{ flex: 1 }} error={Boolean(fields.heading)} helperText={fields.heading ?? 'Optional. Shown above the text.'} />
            {hasCodeContent && (
              <TextField select label="Position" value={draft.placement} onChange={(e) => setDraft({ ...draft, placement: e.target.value as SectionDraft['placement'] })} sx={{ minWidth: 220 }} helperText="Before or after the parts of the page that are built in code.">
                <MenuItem value="TOP">Before the built-in parts</MenuItem>
                <MenuItem value="BOTTOM">After the built-in parts</MenuItem>
              </TextField>
            )}
            <FormControlLabel control={<Switch checked={draft.visible} onChange={(e) => setDraft({ ...draft, visible: e.target.checked })} />} label="Visible to visitors" />
          </Stack>
          <RichTextEditor key={editorKey} initial={draft.body} label={`Text of section ${title}`} onChange={(body) => setDraft((d) => ({ ...d, body }))} error={bodyError ? `${bodyError[1]} (at ${bodyError[0].replace(/^body\/?/, '') || 'the document'})` : undefined} />
          <Box sx={{ display: 'flex', gap: 1, justifyContent: 'flex-end' }}>
            {isAdmin && (
              <Button color="error" onClick={() => setConfirmDelete(true)} sx={{ mr: 'auto' }}>
                Delete section
              </Button>
            )}
            <Button
              onClick={() => {
                setDraft(saved);
                setEditorKey((k) => k + 1);
              }}
              disabled={!dirty || save.isPending}
            >
              Undo changes
            </Button>
            <Button variant="contained" onClick={() => save.mutate()} disabled={!dirty || save.isPending}>
              {save.isPending ? 'Saving...' : 'Save section'}
            </Button>
          </Box>
        </Stack>
      </AccordionDetails>
      <ConfirmDialog open={confirmDelete} title="Delete this section?" confirmLabel="Delete" danger busy={remove.isPending} onConfirm={() => { setConfirmDelete(false); remove.mutate(); }} onClose={() => setConfirmDelete(false)}>
        "{title}" is deleted. This cannot be undone. To take it off the site for now, switch off "Visible to visitors" instead.
      </ConfirmDialog>
    </Accordion>
  );
}