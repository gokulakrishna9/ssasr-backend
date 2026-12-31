import { Suspense, useEffect, useMemo, useState } from 'react';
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
import Skeleton from '@mui/material/Skeleton';
import { findComponent } from '../../cms/components/registry';
import { useMutation } from '@tanstack/react-query';
import { deleteSection, updateSection } from '../api/endpoints';
import type { ClaimWarning, SectionView } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import ConflictNotice from '../common/ConflictNotice';
import { fieldErrorsOf, isStale, messageOf } from '../common/errors';
import RichTextEditor from '../editor/RichTextEditor';
import ImportWordDialog from '../importers/ImportWordDialog';
import type { WordResult } from '../importers/ImportWordDialog';
import { appendDoc } from '../importers/word';
import { createWordSections, imageNotes } from '../importers/wordSections';
import { draftOf, plainText, sameDraft } from './drafts';
import type { SectionDraft } from './drafts';
import { fieldLabel } from './labels';
import LayoutControls from './LayoutControls';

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
      updateSection(section.id, {
        version: section.version,
        placement: draft.placement,
        heading: draft.heading.trim() || null,
        // a component section sends its configuration instead of a body (layout spec, Requirement 11)
        ...(draft.component ? { component: { config: draft.component.config } } : { body: draft.body }),
        visible: draft.visible,
        layout: draft.layout,
      }),
    onSuccess: async (c) => {
      setWarnings(c.warnings);
      await onChanged();
    },
    onError: (e) => {
      if (isStale(e)) setConflictText(`${draft.heading}\n\n${draft.component ? JSON.stringify(draft.component.config, null, 2) : plainText(draft.body)}`.trim());
    },
  });
  const remove = useMutation({ mutationFn: () => deleteSection(section.id), onSuccess: () => onChanged() });
  // Word import (layout spec, Requirements 13.7 to 13.10)
  const [wordOpen, setWordOpen] = useState(false);
  const [wordNotes, setWordNotes] = useState<string[]>([]);
  const wordSplit = useMutation({
    mutationFn: (result: WordResult) => createWordSections(section.tabId, draft.placement, result),
    onSuccess: async () => {
      setWordOpen(false);
      await onChanged();
    },
  });
  const fields = fieldErrorsOf(save.error);
  const bodyError = Object.entries(fields).find(([k]) => k === 'body' || k.startsWith('body/'));
  const entry = draft.component ? findComponent(draft.component.type) : undefined;
  const componentError = Object.entries(fields).find(([k]) => k.startsWith('component'));
  const title = draft.heading.trim() || (draft.component ? entry?.label ?? draft.component.type : plainText(draft.body).trim().slice(0, 80)) || '(empty section)';
  const ready = !draft.component || !entry || entry.ready(draft.component.config);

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
          {draft.component ? (
            entry ? (
              <Box>
                {componentError && (
                  <Alert severity="error" sx={{ mb: 1 }}>
                    {componentError[1]} (at {componentError[0].replace(/^component\.(config\.?)?/, '') || 'the component'})
                  </Alert>
                )}
                <Suspense fallback={<Skeleton variant="rounded" height={160} />}>
                  <entry.Form
                    key={editorKey}
                    idPrefix={`section-${section.id}`}
                    value={draft.component.config}
                    onChange={(config: unknown) => setDraft((d) => (d.component ? { ...d, component: { ...d.component, config } } : d))}
                  />
                </Suspense>
              </Box>
            ) : (
              <Alert severity="warning">
                This section is a {draft.component.type} component, which this version of the editor does not know. It can be moved, hidden or deleted.
              </Alert>
            )
          ) : (
            <Box>
              <RichTextEditor key={editorKey} initial={draft.body} label={`Text of section ${title}`} onChange={(body) => setDraft((d) => ({ ...d, body }))} error={bodyError ? `${bodyError[1]} (at ${bodyError[0].replace(/^body\/?/, '') || 'the document'})` : undefined} />
              <Button size="small" sx={{ mt: 1 }} onClick={() => setWordOpen(true)}>
                Import Word document
              </Button>
              {wordNotes.map((n) => (
                <Alert key={n} severity="info" sx={{ mt: 1 }} onClose={() => setWordNotes((all) => all.filter((x) => x !== n))}>
                  {n}
                </Alert>
              ))}
              <ImportWordDialog
                open={wordOpen}
                modes={['replace', 'append', 'split']}
                busy={wordSplit.isPending}
                error={wordSplit.isError ? messageOf(wordSplit.error) : null}
                onClose={() => setWordOpen(false)}
                onImported={(result) => {
                  setWordNotes(imageNotes(result));
                  if (result.mode === 'split') {
                    wordSplit.mutate(result);
                    return;
                  }
                  // replace or append: unsaved text in the editor until Save section (Requirement 13.10)
                  setDraft((d) => ({ ...d, body: result.mode === 'replace' ? result.imported.doc : appendDoc(d.body, result.imported.doc) }));
                  setEditorKey((k) => k + 1);
                  setWordOpen(false);
                }}
              />
            </Box>
          )}
          <LayoutControls idPrefix={`section-${section.id}`} value={draft.layout} onChange={(layout) => setDraft((d) => ({ ...d, layout }))} />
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
            <Button variant="contained" onClick={() => save.mutate()} disabled={!dirty || !ready || save.isPending}>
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