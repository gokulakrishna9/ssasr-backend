import { useCallback, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Breadcrumbs from '@mui/material/Breadcrumbs';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import CircularProgress from '@mui/material/CircularProgress';
import Link from '@mui/material/Link';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link as RouterLink, useNavigate, useParams } from 'react-router-dom';
import { cmsTextShown } from '../../cms/builtInLayout';
import { changeState, deletePage, getPage } from '../api/endpoints';
import type { StateAction } from '../api/endpoints';
import type { ClaimWarning } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import { messageOf } from '../common/errors';
import useUnsavedChanges from '../common/useUnsavedChanges';
import type { SectionDraft } from './drafts';
import { fieldLabel, kindLabel, siteLabel, stateColor, stateLabel } from './labels';
import PageForm from './PageForm';
import { actionsFor } from './PagesListScreen';
import PagePreview from './PagePreview';
import PublishDialog from './PublishDialog';
import TabsEditor from './TabsEditor';

const actionLabel: Record<StateAction, string> = { publish: 'Publish', unpublish: 'Unpublish', archive: 'Archive', restore: 'Restore' };

/** The Page editor (Requirement 9.4, 9.8, 9.10, 9.11). */
export default function PageEditorScreen() {
  const id = Number(useParams().id);
  const { isAdmin } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const detail = useQuery({ queryKey: ['page', id], queryFn: () => getPage(id), enabled: Number.isInteger(id) });
  const [formDirty, setFormDirty] = useState(false);
  const [drafts, setDrafts] = useState<Map<number, SectionDraft>>(new Map());
  const [warnings, setWarnings] = useState<ClaimWarning[] | null>(null);
  const [publishing, setPublishing] = useState(false);
  const [previewing, setPreviewing] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);

  const onDraft = useCallback((sectionId: number, draft: SectionDraft | null) => {
    setDrafts((old) => {
      if (draft === null ? !old.has(sectionId) : old.get(sectionId) === draft) return old;
      const next = new Map(old);
      if (draft === null) next.delete(sectionId);
      else next.set(sectionId, draft);
      return next;
    });
  }, []);
  const dirty = formDirty || drafts.size > 0;
  useUnsavedChanges(dirty);

  const reload = useCallback(async () => {
    await queryClient.invalidateQueries({ queryKey: ['page', id] });
    await queryClient.invalidateQueries({ queryKey: ['pages'] });
    await queryClient.invalidateQueries({ queryKey: ['all-pages'] });
  }, [queryClient, id]);

  const act = useMutation({
    mutationFn: (action: StateAction) => changeState(id, action, { version: detail.data?.page.version }),
    onSuccess: async (c) => {
      setNotice(`The page is now ${stateLabel[c.page.state].toLowerCase()}.`);
      await reload();
    },
  });
  const remove = useMutation({
    mutationFn: () => deletePage(id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['pages'] });
      navigate('/admin', { replace: true });
    },
  });

  if (detail.isLoading) return <CircularProgress aria-label="Loading" />;
  if (detail.isError || !detail.data) return <Alert severity="error">{messageOf(detail.error)}</Alert>;
  const { page, tabs } = detail.data;
  const shownWarnings = warnings ?? detail.data.warnings;

  return (
    <Stack spacing={2}>
      <Breadcrumbs aria-label="breadcrumb">
        <Link component={RouterLink} to="/admin">
          Pages
        </Link>
        <Typography color="text.primary">{page.title}</Typography>
      </Breadcrumbs>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap' }}>
        <Typography variant="h4" component="h1" sx={{ mr: 'auto' }}>
          {page.title}
        </Typography>
        <Chip color={stateColor[page.state]} label={stateLabel[page.state]} />
        <Chip variant="outlined" label={`${kindLabel[page.kind]}, ${siteLabel[page.site]}`} />
        {page.kind === 'CONTENT' && (
          <Button onClick={() => setPreviewing(true)} variant="outlined">
            Preview
          </Button>
        )}
        {page.state === 'PUBLISHED' && page.kind !== 'LINK' && (
          <Button component="a" href={page.path} target="_blank" rel="noopener">
            View on the site
          </Button>
        )}
        {actionsFor(page.state).map((a) => (
          <Button key={a} variant={a === 'publish' ? 'contained' : 'outlined'} onClick={() => (a === 'publish' ? setPublishing(true) : act.mutate(a))} disabled={act.isPending || (a === 'publish' && dirty)} title={a === 'publish' && dirty ? 'Save your changes first' : undefined}>
            {actionLabel[a]}
          </Button>
        ))}
        {isAdmin && (
          <Button color="error" onClick={() => setDeleting(true)}>
            Delete page
          </Button>
        )}
      </Box>
      {notice && <Alert severity="success" onClose={() => setNotice(null)}>{notice}</Alert>}
      {act.isError && <Alert severity="error">{messageOf(act.error)}</Alert>}
      {remove.isError && <Alert severity="error">{messageOf(remove.error)}</Alert>}
      {dirty && <Alert severity="info">You have changes that are not saved. Each section and the page fields have their own Save button.</Alert>}
      {page.kind === 'CONTENT' && !cmsTextShown(page.path) && (
        <Alert severity="warning">
          Edits on this page are saved, but the website keeps showing the built-in layout and text of this page until the layout
          editor of Phase 2 is ready. Its sections would not fit the page's current layout yet.
        </Alert>
      )}
      {shownWarnings.length > 0 && (
        <Alert severity="warning">
          Terms that need documented evidence before visitors see them: {shownWarnings.map((w) => `"${w.term}" in ${fieldLabel[w.field] ?? w.field}`).join(', ')}. Publishing asks for confirmation.
        </Alert>
      )}
      <PageForm
        page={page}
        onDirty={setFormDirty}
        onSaved={async (w) => {
          setWarnings(w.length ? w : null);
          await reload();
        }}
      />
      {page.kind === 'CONTENT' ? (
        <TabsEditor pageId={page.id} tabs={tabs} onDraft={onDraft} onChanged={reload} />
      ) : (
        <Typography color="text.secondary">
          {page.kind === 'GROUP' ? 'A menu group has no text. Visitors who open it go to its first published sub-page.' : 'A menu link has no page of its own. The menu entry opens the link target.'}
        </Typography>
      )}
      <PublishDialog
        pageId={page.id}
        open={publishing}
        onClose={() => setPublishing(false)}
        onDone={async () => {
          setPublishing(false);
          setNotice('The page is now published.');
          await reload();
        }}
      />
      {previewing && <PagePreview detail={detail.data} drafts={drafts} open onClose={() => setPreviewing(false)} />}
      <ConfirmDialog open={deleting} title={`Delete "${page.title}"?`} confirmLabel="Delete" danger busy={remove.isPending} onConfirm={() => remove.mutate()} onClose={() => setDeleting(false)}>
        The page, its tabs and its sections are deleted. This cannot be undone. A page with sub-pages cannot be deleted.
      </ConfirmDialog>
    </Stack>
  );
}