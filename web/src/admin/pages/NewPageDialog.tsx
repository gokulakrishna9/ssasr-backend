import { useState } from 'react';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import FormControlLabel from '@mui/material/FormControlLabel';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import TextField from '@mui/material/TextField';
import MenuItem from '@mui/material/MenuItem';
import { useMutation } from '@tanstack/react-query';
import { createPage } from '../api/endpoints';
import type { NewPage } from '../api/endpoints';
import type { PageChange, PageKind, Site } from '../api/types';
import { fieldErrorsOf, messageOf } from '../common/errors';
import ParentSelect from './ParentSelect';
import { kindLabel, siteLabel } from './labels';

export const PATH_RULE = 'Lower-case letters, digits and hyphens, in parts separated by /. For example /biophoton/about/history.';

const empty = { site: 'MAIN' as Site, kind: 'CONTENT' as PageKind, path: '', linkTarget: '', parentId: null as number | null, title: '', menuLabel: '', showInMenu: true, sortOrder: 0 };

export default function NewPageDialog({ open, onClose, onCreated }: { open: boolean; onClose: () => void; onCreated: (c: PageChange) => void }) {
  const [form, setForm] = useState(empty);
  const create = useMutation({
    mutationFn: () => {
      const p: NewPage = { site: form.site, kind: form.kind, title: form.title.trim(), parentId: form.parentId, showInMenu: form.showInMenu, sortOrder: form.sortOrder };
      if (form.kind === 'LINK') p.linkTarget = form.linkTarget.trim();
      else p.path = form.path.trim();
      if (form.menuLabel.trim()) p.menuLabel = form.menuLabel.trim();
      return createPage(p);
    },
    onSuccess: (c) => {
      setForm(empty);
      onCreated(c);
    },
  });
  const fields = fieldErrorsOf(create.error);
  const set = (patch: Partial<typeof form>) => setForm({ ...form, ...patch });
  return (
    <Dialog open={open} onClose={onClose} aria-labelledby="new-page-title" maxWidth="sm" fullWidth>
      <DialogTitle id="new-page-title">New page</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          {create.isError && !Object.keys(fields).length && <Alert severity="error">{messageOf(create.error)}</Alert>}
          <TextField select label="Kind" value={form.kind} onChange={(e) => set({ kind: e.target.value as PageKind })} helperText="A menu group has no text and opens its first sub-page. A menu link points to another address.">
            {(Object.keys(kindLabel) as PageKind[]).map((k) => (
              <MenuItem key={k} value={k}>
                {kindLabel[k]}
              </MenuItem>
            ))}
          </TextField>
          <TextField select label="Site" value={form.site} onChange={(e) => set({ site: e.target.value as Site })}>
            {(Object.keys(siteLabel) as Site[]).map((s) => (
              <MenuItem key={s} value={s}>
                {siteLabel[s]}
              </MenuItem>
            ))}
          </TextField>
          <TextField label="Title" value={form.title} onChange={(e) => set({ title: e.target.value })} required inputProps={{ maxLength: 200 }} error={Boolean(fields.title)} helperText={fields.title} />
          {form.kind === 'LINK' ? (
            <TextField label="Link target" value={form.linkTarget} onChange={(e) => set({ linkTarget: e.target.value })} required error={Boolean(fields.linkTarget)} helperText={fields.linkTarget ?? 'A path of this site (/current-research) or an https:// address.'} />
          ) : (
            <TextField label="Path" value={form.path} onChange={(e) => set({ path: e.target.value })} required error={Boolean(fields.path)} helperText={fields.path ?? PATH_RULE} />
          )}
          <ParentSelect value={form.parentId} onChange={(parentId) => set({ parentId })} error={fields.parentId} />
          <TextField label="Menu label" value={form.menuLabel} onChange={(e) => set({ menuLabel: e.target.value })} inputProps={{ maxLength: 200 }} helperText={fields.menuLabel ?? 'Empty: the title.'} error={Boolean(fields.menuLabel)} />
          <TextField label="Position in the menu" type="number" value={form.sortOrder} onChange={(e) => set({ sortOrder: Number(e.target.value) })} helperText="Smaller numbers come first among the pages with the same parent." />
          <FormControlLabel control={<Switch checked={form.showInMenu} onChange={(e) => set({ showInMenu: e.target.checked })} />} label="Show in the menu" />
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={() => create.mutate()} disabled={create.isPending || !form.title.trim()}>
          Create
        </Button>
      </DialogActions>
    </Dialog>
  );
}