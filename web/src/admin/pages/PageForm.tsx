import { useEffect, useMemo, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import FormControlLabel from '@mui/material/FormControlLabel';
import Grid from '@mui/material/Grid';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Switch from '@mui/material/Switch';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useMutation } from '@tanstack/react-query';
import { updatePage } from '../api/endpoints';
import type { ClaimWarning, PageView, Site } from '../api/types';
import ConflictNotice from '../common/ConflictNotice';
import { fieldErrorsOf, isStale, messageOf } from '../common/errors';
import { siteLabel } from './labels';
import { PATH_RULE } from './NewPageDialog';
import ParentSelect from './ParentSelect';

import { TAB_STYLES } from '../../cms/layout/types';
import type { TabStyle } from '../../cms/layout/types';

const tabStyleLabel: Record<TabStyle, string> = { STANDARD: 'Standard tabs (as today)', PILLS: 'Rounded buttons', SIDE: 'Side tabs (left of the text)' };
interface Form {
  site: Site;
  path: string;
  linkTarget: string;
  parentId: number | null;
  title: string;
  menuLabel: string;
  showInMenu: boolean;
  sortOrder: number;
  metaDescription: string;
  tabStyle: TabStyle;
}

const formOf = (p: PageView): Form => ({
  site: p.site,
  path: p.path,
  linkTarget: p.linkTarget ?? '',
  parentId: p.parentId,
  title: p.title,
  menuLabel: p.menuLabel,
  showInMenu: p.showInMenu,
  sortOrder: p.sortOrder,
  metaDescription: p.metaDescription ?? '',
  tabStyle: p.tabStyle ?? 'STANDARD',
});

/** The page fields (Requirement 9.4) with their own Save and `version`. */
export default function PageForm({ page, onDirty, onSaved }: { page: PageView; onDirty: (dirty: boolean) => void; onSaved: (warnings: ClaimWarning[]) => Promise<unknown> }) {
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const saved = useMemo(() => formOf(page), [page.id, page.version]);
  const [form, setForm] = useState<Form>(saved);
  const [conflict, setConflict] = useState<string | null>(null);
  useEffect(() => setForm(saved), [saved]);
  const dirty = JSON.stringify(form) !== JSON.stringify(saved);
  useEffect(() => onDirty(dirty), [dirty, onDirty]);
  useEffect(() => () => onDirty(false), [onDirty]);

  const save = useMutation({
    mutationFn: () =>
      updatePage(page.id, {
        version: page.version,
        site: form.site,
        ...(page.kind === 'LINK' ? { linkTarget: form.linkTarget.trim() } : { path: form.path.trim() }),
        parentId: form.parentId,
        title: form.title.trim(),
        menuLabel: form.menuLabel.trim(),
        showInMenu: form.showInMenu,
        sortOrder: form.sortOrder,
        metaDescription: form.metaDescription.trim() || null,
        tabStyle: form.tabStyle,
      }),
    onSuccess: (c) => onSaved(c.warnings),
    onError: (e) => {
      if (isStale(e)) setConflict(`Title: ${form.title}\nMenu label: ${form.menuLabel}\nPath: ${form.path}\nDescription: ${form.metaDescription}`);
    },
  });
  const f = fieldErrorsOf(save.error);
  const set = (patch: Partial<Form>) => setForm({ ...form, ...patch });

  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Typography variant="h6" component="h2" gutterBottom>
        Page
      </Typography>
      {conflict !== null && (
        <ConflictNotice
          yourText={conflict}
          onDismiss={() => setConflict(null)}
          onReload={() => {
            setConflict(null);
            save.reset();
            void onSaved([]);
          }}
        />
      )}
      {save.isError && !isStale(save.error) && !Object.keys(f).length && <Alert severity="error" sx={{ mb: 2 }}>{messageOf(save.error)}</Alert>}
      <Grid container spacing={2}>
        <Grid item xs={12} md={6}>
          <TextField label="Title" value={form.title} onChange={(e) => set({ title: e.target.value })} fullWidth required inputProps={{ maxLength: 200 }} error={Boolean(f.title)} helperText={f.title ?? ' '} />
        </Grid>
        <Grid item xs={12} md={6}>
          {page.kind === 'LINK' ? (
            <TextField label="Link target" value={form.linkTarget} onChange={(e) => set({ linkTarget: e.target.value })} fullWidth required error={Boolean(f.linkTarget)} helperText={f.linkTarget ?? 'A path of this site or an https:// address.'} />
          ) : (
            <TextField label="Path" value={form.path} onChange={(e) => set({ path: e.target.value })} fullWidth required error={Boolean(f.path)} helperText={f.path ?? PATH_RULE} />
          )}
        </Grid>
        <Grid item xs={12} md={6}>
          <TextField label="Menu label" value={form.menuLabel} onChange={(e) => set({ menuLabel: e.target.value })} fullWidth required inputProps={{ maxLength: 200 }} error={Boolean(f.menuLabel)} helperText={f.menuLabel ?? ' '} />
        </Grid>
        <Grid item xs={12} md={6}>
          <ParentSelect value={form.parentId} excludeId={page.id} onChange={(parentId) => set({ parentId })} error={f.parentId} />
        </Grid>
        <Grid item xs={6} md={3}>
          <TextField label="Position in the menu" type="number" value={form.sortOrder} onChange={(e) => set({ sortOrder: Number(e.target.value) })} fullWidth error={Boolean(f.sortOrder)} helperText={f.sortOrder ?? 'Smaller comes first.'} />
        </Grid>
        <Grid item xs={6} md={3}>
          <TextField select label="Site" value={form.site} onChange={(e) => set({ site: e.target.value as Site })} fullWidth helperText=" ">
            {(Object.keys(siteLabel) as Site[]).map((s) => <MenuItem key={s} value={s}>{siteLabel[s]}</MenuItem>)}
          </TextField>
        </Grid>
        <Grid item xs={12} md={6}>
          <FormControlLabel control={<Switch checked={form.showInMenu} onChange={(e) => set({ showInMenu: e.target.checked })} />} label="Show in the menu" />
        </Grid>
        {page.kind === 'CONTENT' && (
          <Grid item xs={12} md={6}>
            <TextField select label="Tab bar style" value={form.tabStyle} onChange={(e) => set({ tabStyle: e.target.value as TabStyle })} fullWidth helperText="Shown when the page has more than one visible tab. Side tabs move above the text on phones.">
              {TAB_STYLES.map((s) => (
                <MenuItem key={s} value={s}>
                  {tabStyleLabel[s]}
                </MenuItem>
              ))}
            </TextField>
          </Grid>
        )}
        {page.kind !== 'LINK' && (
          <Grid item xs={12}>
            <TextField label="Description for search engines" value={form.metaDescription} onChange={(e) => set({ metaDescription: e.target.value })} fullWidth multiline minRows={2} inputProps={{ maxLength: 300 }} error={Boolean(f.metaDescription)} helperText={f.metaDescription ?? `${form.metaDescription.length} of 300 characters`} />
          </Grid>
        )}
      </Grid>
      <Box sx={{ display: 'flex', gap: 1, justifyContent: 'flex-end', mt: 1 }}>
        <Button onClick={() => setForm(saved)} disabled={!dirty || save.isPending}>
          Undo changes
        </Button>
        <Button variant="contained" onClick={() => save.mutate()} disabled={!dirty || save.isPending}>
          {save.isPending ? 'Saving...' : 'Save page'}
        </Button>
      </Box>
    </Paper>
  );
}