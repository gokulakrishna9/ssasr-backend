import { useEffect, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useMutation } from '@tanstack/react-query';
import { createTab, deleteTab, reorderTabs, updateTab } from '../api/endpoints';
import type { TabDetailView } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import { fieldErrorsOf, isStale, messageOf } from '../common/errors';
import type { SectionDraft } from './drafts';
import { moved } from './SectionList';
import SectionList from './SectionList';
import { TabBuiltInLayoutPanel } from './BuiltInLayoutPanel';

export const MAX_TABS = 10;
const SLUG_RULE = 'Lower-case letters, digits and hyphens. Shown in the address as ?tab=...';

function TabDialog({ tab, open, onClose, onSaved, pageId }: { tab: TabDetailView | null; open: boolean; onClose: () => void; onSaved: (slug?: string) => Promise<unknown>; pageId: number }) {
  const [form, setForm] = useState({ title: '', slug: '', visible: true, hasCodeContent: false, pageTitle: '' });
  useEffect(() => {
    if (open) setForm(tab ? { title: tab.title, slug: tab.slug, visible: tab.visible, hasCodeContent: tab.hasCodeContent, pageTitle: tab.pageTitle ?? '' } : { title: '', slug: '', visible: true, hasCodeContent: false, pageTitle: '' });
  }, [open, tab]);
  const save = useMutation({
    mutationFn: () =>
      tab
        ? updateTab(tab.id, { version: tab.version, title: form.title.trim(), slug: form.slug.trim(), visible: form.visible, hasCodeContent: form.hasCodeContent, pageTitle: form.pageTitle.trim() })
        : createTab(pageId, { title: form.title.trim(), ...(form.slug.trim() ? { slug: form.slug.trim() } : {}), visible: form.visible }),
    onSuccess: async (t) => {
      await onSaved(t.slug);
      onClose();
    },
  });
  const fields = fieldErrorsOf(save.error);
  return (
    <Dialog open={open} onClose={onClose} aria-labelledby="tab-dialog-title" maxWidth="sm" fullWidth>
      <DialogTitle id="tab-dialog-title">{tab ? `Tab "${tab.title}"` : 'New tab'}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          {save.isError && !Object.keys(fields).length && <Alert severity={isStale(save.error) ? 'warning' : 'error'}>{isStale(save.error) ? 'Someone else changed this tab. Close the dialog; the page is reloaded.' : messageOf(save.error)}</Alert>}
          <TextField label="Title" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required inputProps={{ maxLength: 100 }} error={Boolean(fields.title)} helperText={fields.title} autoFocus />
          <TextField label="Short name in the address" value={form.slug} onChange={(e) => setForm({ ...form, slug: e.target.value })} required={Boolean(tab)} inputProps={{ maxLength: 60 }} error={Boolean(fields.slug)} helperText={fields.slug ?? (tab ? SLUG_RULE : `${SLUG_RULE} Empty: made from the title.`)} />
          {tab && (
            <TextField label="Browser title" value={form.pageTitle} onChange={(e) => setForm({ ...form, pageTitle: e.target.value })} inputProps={{ maxLength: 200 }} error={Boolean(fields.pageTitle)} helperText={fields.pageTitle ?? 'Shown in the browser tab while this tab is selected. Empty: the page title.'} />
          )}
          <FormControlLabel control={<Switch checked={form.visible} onChange={(e) => setForm({ ...form, visible: e.target.checked })} />} label="Visible to visitors" />
          {tab && (
            <FormControlLabel
              control={<Switch checked={form.hasCodeContent} onChange={(e) => setForm({ ...form, hasCodeContent: e.target.checked })} />}
              label="This tab also shows parts that are built in code (sections can go before or after them)"
            />
          )}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={() => save.mutate()} disabled={save.isPending || !form.title.trim() || (Boolean(tab) && !form.slug.trim())}>
          Save
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/**
 * The tabs of a content page (Requirement 9.4): select, add, rename, hide, reorder, and (ADMIN) delete. A page keeps
 * at least one tab, so delete is off for the last one; at most ten tabs.
 */
export default function TabsEditor({ pageId, pagePath, tabs, onDraft, onChanged }: { pageId: number; pagePath: string; tabs: TabDetailView[]; onDraft: (id: number, d: SectionDraft | null) => void; onChanged: () => Promise<unknown> }) {
  const { isAdmin } = useAuth();
  const [selectedSlug, setSelectedSlug] = useState(tabs[0]?.slug);
  const [dialog, setDialog] = useState<'new' | 'edit' | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const selected = tabs.find((t) => t.slug === selectedSlug) ?? tabs[0];
  const index = tabs.findIndex((t) => t.id === selected?.id);

  const reorder = useMutation({ mutationFn: (ids: number[]) => reorderTabs(pageId, ids), onSettled: () => onChanged() });
  const remove = useMutation({
    mutationFn: (id: number) => deleteTab(id),
    onSuccess: async () => {
      setConfirmDelete(false);
      setSelectedSlug(tabs[0]?.slug);
      await onChanged();
    },
  });
  const ids = tabs.map((t) => t.id);
  if (!selected) return null;

  return (
    <Box>
      <Box sx={{ borderBottom: 1, borderColor: 'divider', display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
        <Tabs value={selected.slug} onChange={(_, slug: string) => setSelectedSlug(slug)} variant="scrollable" aria-label="Tabs of the page" sx={{ flex: 1, minWidth: 0 }}>
          {tabs.map((t) => (
            <Tab key={t.id} value={t.slug} label={<span>{t.title}{!t.visible && <Chip size="small" label="Hidden" sx={{ ml: 1 }} />}</span>} />
          ))}
        </Tabs>
        <Button size="small" onClick={() => setDialog('new')} disabled={tabs.length >= MAX_TABS} title={tabs.length >= MAX_TABS ? `A page has at most ${MAX_TABS} tabs` : undefined}>
          Add tab
        </Button>
      </Box>
      <Stack direction="row" spacing={1} sx={{ my: 1, flexWrap: 'wrap' }} useFlexGap>
        <Button size="small" onClick={() => setDialog('edit')}>
          Rename or hide tab
        </Button>
        <Button size="small" onClick={() => reorder.mutate(moved(ids, selected.id, -1))} disabled={index <= 0 || reorder.isPending} aria-label={`Move tab ${selected.title} left`}>
          Move left
        </Button>
        <Button size="small" onClick={() => reorder.mutate(moved(ids, selected.id, 1))} disabled={index >= tabs.length - 1 || reorder.isPending} aria-label={`Move tab ${selected.title} right`}>
          Move right
        </Button>
        {isAdmin && (
          <Button size="small" color="error" onClick={() => setConfirmDelete(true)} disabled={tabs.length <= 1} title={tabs.length <= 1 ? 'A page keeps at least one tab' : undefined}>
            Delete tab
          </Button>
        )}
      </Stack>
      <TabBuiltInLayoutPanel key={selected.id} pagePath={pagePath} tab={selected} isAdmin={isAdmin} onChanged={onChanged} />
      {(reorder.isError || remove.isError) && <Alert severity="error" sx={{ mb: 1 }}>{messageOf(reorder.error ?? remove.error)}</Alert>}
      {tabs.length > 1 && (
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Visitors see a tab bar because this page has more than one tab. A page with one tab shows no tab bar.
        </Typography>
      )}
      <Stack spacing={3} sx={{ mt: 1 }}>
        <SectionList
          key={`${selected.id}-TOP`}
          tabId={selected.id}
          placement="TOP"
          title={selected.hasCodeContent ? 'Sections before the built-in parts' : 'Sections'}
          sections={selected.sections.filter((s) => s.placement === 'TOP')}
          hasCodeContent={selected.hasCodeContent}
          onDraft={onDraft}
          onChanged={onChanged}
        />
        {selected.hasCodeContent && (
          <SectionList
            key={`${selected.id}-BOTTOM`}
            tabId={selected.id}
            placement="BOTTOM"
            title="Sections after the built-in parts"
            sections={selected.sections.filter((s) => s.placement === 'BOTTOM')}
            hasCodeContent
            onDraft={onDraft}
            onChanged={onChanged}
          />
        )}
      </Stack>
      <TabDialog
        tab={dialog === 'edit' ? selected : null}
        open={dialog !== null}
        pageId={pageId}
        onClose={() => setDialog(null)}
        onSaved={async (slug) => {
          if (slug) setSelectedSlug(slug);
          await onChanged();
        }}
      />
      <ConfirmDialog open={confirmDelete} title={`Delete the tab "${selected.title}"?`} confirmLabel="Delete" danger busy={remove.isPending} onConfirm={() => remove.mutate(selected.id)} onClose={() => setConfirmDelete(false)}>
        The tab and its {selected.sections.length} sections are deleted. This cannot be undone.
      </ConfirmDialog>
    </Box>
  );
}