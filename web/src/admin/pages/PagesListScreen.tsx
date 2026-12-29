import { useEffect, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Link from '@mui/material/Link';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import Table from '@mui/material/Table';
import TableBody from '@mui/material/TableBody';
import TableCell from '@mui/material/TableCell';
import TableContainer from '@mui/material/TableContainer';
import TableHead from '@mui/material/TableHead';
import TablePagination from '@mui/material/TablePagination';
import TableRow from '@mui/material/TableRow';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import { changeState, deletePage, listPages } from '../api/endpoints';
import type { PageFilter, StateAction } from '../api/endpoints';
import type { PageKind, PageState, PageView, Site } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import { messageOf } from '../common/errors';
import { kindLabel, siteLabel, stateColor, stateLabel } from './labels';
import NewPageDialog from './NewPageDialog';
import PublishDialog from './PublishDialog';

/** The actions a page allows in its state (Requirement 6.5). Publishing goes through its own dialog. */
export function actionsFor(state: PageState): StateAction[] {
  switch (state) {
    case 'DRAFT':
      return ['publish'];
    case 'PUBLISHED':
      return ['unpublish', 'archive'];
    case 'ARCHIVED':
      return ['restore'];
  }
}
const actionLabel: Record<StateAction, string> = { publish: 'Publish', unpublish: 'Unpublish', archive: 'Archive', restore: 'Restore' };

function useDebounced<T>(value: T, ms: number): T {
  const [v, setV] = useState(value);
  useEffect(() => {
    const t = setTimeout(() => setV(value), ms);
    return () => clearTimeout(t);
  }, [value, ms]);
  return v;
}

/** The Pages screen (Requirement 9.3). */
export default function PagesListScreen() {
  const { isAdmin } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [q, setQ] = useState('');
  const [site, setSite] = useState<Site | ''>('');
  const [state, setState] = useState<PageState | ''>('');
  const [kind, setKind] = useState<PageKind | ''>('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [creating, setCreating] = useState(false);
  const [publishing, setPublishing] = useState<number | null>(null);
  const [deleting, setDeleting] = useState<PageView | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const search = useDebounced(q.trim(), 300);
  const filter: PageFilter = { q: search, site, state, kind, page, size, sort: 'updatedAt', order: 'desc' };
  const list = useQuery({ queryKey: ['pages', filter], queryFn: () => listPages(filter), placeholderData: keepPreviousData });
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['pages'] });

  const act = useMutation({
    mutationFn: ({ p, action }: { p: PageView; action: StateAction }) => changeState(p.id, action, { version: p.version }),
    onSuccess: async (c) => {
      setNotice(`"${c.page.title}" is now ${stateLabel[c.page.state].toLowerCase()}.`);
      await refresh();
    },
  });
  const remove = useMutation({
    mutationFn: (p: PageView) => deletePage(p.id),
    onSuccess: async () => {
      setNotice(`"${deleting?.title}" was deleted.`);
      setDeleting(null);
      await refresh();
    },
  });

  const resetPaging = <T,>(setter: (v: T) => void) => (v: T) => {
    setter(v);
    setPage(0);
  };

  return (
    <Stack spacing={2}>
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 2, flexWrap: 'wrap' }}>
        <Typography variant="h4" component="h1">
          Pages
        </Typography>
        <Button variant="contained" onClick={() => setCreating(true)}>
          New page
        </Button>
      </Box>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
        <TextField label="Search titles" size="small" value={q} onChange={(e) => resetPaging(setQ)(e.target.value)} sx={{ minWidth: 260 }} />
        <TextField select label="Site" size="small" value={site} onChange={(e) => resetPaging(setSite)(e.target.value as Site | '')} sx={{ minWidth: 150 }}>
          <MenuItem value="">All sites</MenuItem>
          {(Object.keys(siteLabel) as Site[]).map((s) => <MenuItem key={s} value={s}>{siteLabel[s]}</MenuItem>)}
        </TextField>
        <TextField select label="State" size="small" value={state} onChange={(e) => resetPaging(setState)(e.target.value as PageState | '')} sx={{ minWidth: 150 }}>
          <MenuItem value="">All states</MenuItem>
          {(Object.keys(stateLabel) as PageState[]).map((s) => <MenuItem key={s} value={s}>{stateLabel[s]}</MenuItem>)}
        </TextField>
        <TextField select label="Kind" size="small" value={kind} onChange={(e) => resetPaging(setKind)(e.target.value as PageKind | '')} sx={{ minWidth: 150 }}>
          <MenuItem value="">All kinds</MenuItem>
          {(Object.keys(kindLabel) as PageKind[]).map((k) => <MenuItem key={k} value={k}>{kindLabel[k]}</MenuItem>)}
        </TextField>
      </Stack>
      {notice && <Alert severity="success" onClose={() => setNotice(null)}>{notice}</Alert>}
      {(act.isError || remove.isError) && <Alert severity="error">{messageOf(act.error ?? remove.error)}</Alert>}
      {list.isError && <Alert severity="error">{messageOf(list.error)}</Alert>}
      <TableContainer component={Paper} variant="outlined">
        <Table size="small" aria-label="Pages">
          <TableHead>
            <TableRow>
              <TableCell>Title</TableCell>
              <TableCell>Path</TableCell>
              <TableCell>Site</TableCell>
              <TableCell>Kind</TableCell>
              <TableCell>State</TableCell>
              <TableCell>Last change</TableCell>
              <TableCell align="right">Actions</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {list.data?.items.map((p) => (
              <TableRow key={p.id} hover>
                <TableCell>
                  <Link component={RouterLink} to={`/admin/pages/${p.id}`}>
                    {p.title}
                  </Link>
                </TableCell>
                <TableCell sx={{ fontFamily: 'monospace', fontSize: 13 }}>{p.kind === 'LINK' ? `→ ${p.linkTarget}` : p.path}</TableCell>
                <TableCell>{siteLabel[p.site]}</TableCell>
                <TableCell>{kindLabel[p.kind]}</TableCell>
                <TableCell>
                  <Chip size="small" color={stateColor[p.state]} label={stateLabel[p.state]} />
                </TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>{new Date(p.updatedAt).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })}</TableCell>
                <TableCell align="right">
                  <Stack direction="row" spacing={1} justifyContent="flex-end">
                    <Button size="small" component={RouterLink} to={`/admin/pages/${p.id}`} aria-label={`Edit ${p.title}`}>
                      Edit
                    </Button>
                    {actionsFor(p.state).map((a) => (
                      <Button
                        key={a}
                        size="small"
                        onClick={() => (a === 'publish' ? setPublishing(p.id) : act.mutate({ p, action: a }))}
                        disabled={act.isPending}
                        aria-label={`${actionLabel[a]} ${p.title}`}
                      >
                        {actionLabel[a]}
                      </Button>
                    ))}
                    {isAdmin && (
                      <Button size="small" color="error" onClick={() => setDeleting(p)} aria-label={`Delete ${p.title}`}>
                        Delete
                      </Button>
                    )}
                  </Stack>
                </TableCell>
              </TableRow>
            ))}
            {list.data && list.data.items.length === 0 && (
              <TableRow>
                <TableCell colSpan={7}>No pages match.</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
        <TablePagination
          component="div"
          count={list.data?.totalElements ?? 0}
          page={page}
          rowsPerPage={size}
          rowsPerPageOptions={[20, 50, 100]}
          onPageChange={(_, p) => setPage(p)}
          onRowsPerPageChange={(e) => {
            setSize(Number(e.target.value));
            setPage(0);
          }}
        />
      </TableContainer>
      <NewPageDialog open={creating} onClose={() => setCreating(false)} onCreated={(c) => { setCreating(false); void refresh(); navigate(`/admin/pages/${c.page.id}`); }} />
      <PublishDialog
        pageId={publishing}
        open={publishing !== null}
        onClose={() => setPublishing(null)}
        onDone={(c) => {
          setPublishing(null);
          setNotice(`"${c.page.title}" is now published.`);
          void refresh();
          void queryClient.invalidateQueries({ queryKey: ['page', c.page.id] });
        }}
      />
      <ConfirmDialog open={deleting !== null} title={`Delete "${deleting?.title ?? ''}"?`} confirmLabel="Delete" danger busy={remove.isPending} onConfirm={() => deleting && remove.mutate(deleting)} onClose={() => setDeleting(null)}>
        The page, its tabs and its sections are deleted. This cannot be undone. Images stay in the media library.
      </ConfirmDialog>
    </Stack>
  );
}