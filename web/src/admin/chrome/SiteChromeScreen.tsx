import { useEffect, useMemo, useState } from 'react';
import Alert from '@mui/material/Alert';
import AppBar from '@mui/material/AppBar';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Chip from '@mui/material/Chip';
import CircularProgress from '@mui/material/CircularProgress';
import Dialog from '@mui/material/Dialog';
import FormControlLabel from '@mui/material/FormControlLabel';
import Stack from '@mui/material/Stack';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Toolbar from '@mui/material/Toolbar';
import Typography from '@mui/material/Typography';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ComponentImageProvider } from '../../cms/components/ComponentImage';
import { FooterChromeRow } from '../../components/SiteChromeParts';
import SiteHeader from '../../components/SiteHeader';
import { navigationData } from '../../data/navigation';
import { getSiteChromeDraft, publishSiteChrome, saveSiteChrome } from '../api/endpoints';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import { fieldErrorsOf, isForbidden, isStale, messageOf } from '../common/errors';
import useUnsavedChanges from '../common/useUnsavedChanges';
import { PREVIEW_SIZES, PreviewComponentImage, ScaledFrame } from '../pages/PagePreview';
import ChromePartEditor from './ChromePartEditor';
import { fieldLabel, forSave, toPreview } from './model';
import type { ChromeContent, SiteChromeDraft } from './model';

type PreviewSize = (typeof PREVIEW_SIZES)[number];

/**
 * The header and footer with unsaved changes at phone, tablet and desktop width (Requirement 15.10). The header is the
 * website's own; the footer shows its new row, with today's columns as a placeholder, because the columns follow the
 * browser window and cannot take the preview's width.
 */
function ChromePreview({ content, open, onClose }: { content: ChromeContent; open: boolean; onClose: () => void }) {
  const [size, setSize] = useState<PreviewSize>(PREVIEW_SIZES[2]);
  const shown = toPreview(content);
  return (
    <Dialog open={open} onClose={onClose} fullScreen aria-labelledby="chrome-preview-title">
      <AppBar position="sticky" color="default" elevation={1}>
        <Toolbar sx={{ gap: 2, flexWrap: 'wrap' }}>
          <Typography id="chrome-preview-title" sx={{ flex: 1, minWidth: 240 }}>
            Preview of the header and footer, with unsaved changes. Visitors see them once they are saved and published.
          </Typography>
          <ToggleButtonGroup size="small" exclusive value={size.id} aria-label="Screen size of the preview"
            onChange={(_, id: string | null) => { const next = PREVIEW_SIZES.find((s) => s.id === id); if (next) setSize(next); }}>
            {PREVIEW_SIZES.map((s) => (
              <ToggleButton key={s.id} value={s.id} aria-label={`${s.label}, ${s.width} pixels wide`}>
                {s.label}
              </ToggleButton>
            ))}
          </ToggleButtonGroup>
          <Button variant="contained" onClick={onClose}>
            Close preview
          </Button>
        </Toolbar>
      </AppBar>
      <Box sx={{ p: 2, bgcolor: 'grey.100' }}>
        <ScaledFrame width={size.width}>
          <ComponentImageProvider value={PreviewComponentImage}>
            <SiteHeader navItems={navigationData} currentPath="/" chrome={shown.header} collapsed={size.id !== 'desktop'} sx={{ position: 'relative' }} />
            <Box aria-hidden sx={{ height: 240, bgcolor: 'grey.200', color: 'text.secondary', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 14 }}>
              Page content
            </Box>
            <Box data-preview-footer="" sx={{ bgcolor: 'grey.900', color: 'grey.600', py: 1.5, px: 2, '& a': { color: 'grey.600', textDecoration: 'none' } }}>
              <FooterChromeRow part={shown.footer} collapsed={size.id !== 'desktop'} />
              <Box aria-hidden sx={{ height: 80, border: '1px dashed', borderColor: 'grey.700', display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 14 }}>
                Contact and related sites, as today
              </Box>
            </Box>
          </ComponentImageProvider>
        </ScaledFrame>
      </Box>
    </Dialog>
  );
}

function PublishChromeDialog({ draft, open, onClose, onPublished }: { draft: SiteChromeDraft; open: boolean; onClose: () => void; onPublished: (d: SiteChromeDraft) => void }) {
  const [acknowledged, setAcknowledged] = useState(false);
  const publish = useMutation({
    mutationFn: () => publishSiteChrome(draft.version, acknowledged),
    onSuccess: (d) => {
      setAcknowledged(false);
      onPublished(d);
    },
  });
  const fields = Object.entries(fieldErrorsOf(publish.error)).filter(([k]) => k !== 'acknowledgeClaims');
  const close = () => {
    setAcknowledged(false);
    publish.reset();
    onClose();
  };
  const warnings = draft.warnings;
  return (
    <ConfirmDialog
      open={open}
      title="Publish the header and footer?"
      confirmLabel="Publish"
      busy={publish.isPending}
      confirmDisabled={warnings.length > 0 && !acknowledged}
      onConfirm={() => publish.mutate()}
      onClose={close}
    >
      <Typography>Visitors will see the saved header and footer on every page.</Typography>
      {warnings.length > 0 && (
        <>
          <Alert severity="warning" sx={{ my: 1 }}>
            These texts use terms that need documented evidence before they appear in visitor text. Check each one, then confirm.
          </Alert>
          <Box component="ul" aria-label="Claim terms" sx={{ my: 0 }}>
            {warnings.map((w, i) => (
              <li key={i}>
                "{w.term}" in {fieldLabel(w.field)}
              </li>
            ))}
          </Box>
          <FormControlLabel control={<Checkbox checked={acknowledged} onChange={(e) => setAcknowledged(e.target.checked)} />} label="I have checked these terms and they may be published" />
        </>
      )}
      {fields.length > 0 && (
        <Alert severity="error" sx={{ mt: 1 }}>
          Fix these images in the media library first:
          <ul style={{ margin: 0 }}>
            {fields.map(([k, m]) => (
              <li key={k}>
                {fieldLabel(k)}: {m}
              </li>
            ))}
          </ul>
        </Alert>
      )}
      {publish.isError && fields.length === 0 && <Alert severity="error" sx={{ mt: 1 }}>{fieldErrorsOf(publish.error).acknowledgeClaims ?? messageOf(publish.error)}</Alert>}
    </ConfirmDialog>
  );
}

/**
 * "Header and footer" (layout spec, Requirement 15.10): the Logo, the Title and the Extra_Items of the header and the
 * footer, saved as a draft and published as a whole. EDITOR and ADMIN may publish (owner, Q16).
 */
export default function SiteChromeScreen() {
  const { isAdmin } = useAuth();
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: ['site-chrome'], queryFn: getSiteChromeDraft });
  const [content, setContent] = useState<ChromeContent | null>(null);
  const [previewOpen, setPreviewOpen] = useState(false);
  const [publishOpen, setPublishOpen] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const draft = query.data;
  useEffect(() => {
    if (draft) setContent(draft.content);
  }, [draft]);
  const dirty = useMemo(() => Boolean(draft && content && JSON.stringify(forSave(content)) !== JSON.stringify(forSave(draft.content))), [draft, content]);
  useUnsavedChanges(dirty);
  const apply = (d: SiteChromeDraft) => queryClient.setQueryData(['site-chrome'], d);
  const save = useMutation({
    mutationFn: () => saveSiteChrome(draft!.version, forSave(content!)),
    onSuccess: (d) => {
      apply(d);
      setNotice(d.warnings.length > 0 ? `Saved. Some texts use terms that need documented evidence: ${d.warnings.map((w) => `"${w.term}" in ${fieldLabel(w.field)}`).join(', ')}. Publishing will ask for confirmation.` : 'Saved. Visitors see the changes once you publish.');
    },
  });
  const fields = fieldErrorsOf(save.error);
  const error = (field: string) => fields[field];

  if (query.isLoading || (draft && !content)) return <CircularProgress aria-label="Loading" />;
  if (query.isError || !draft || !content) return <Alert severity="error">{messageOf(query.error)}</Alert>;

  const publishedIds = new Set(draft.publishedItemIds);
  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={1} alignItems="center" useFlexGap flexWrap="wrap">
        <Typography variant="h5" component="h1" sx={{ flex: 1, minWidth: 240 }}>
          Header and footer
        </Typography>
        {dirty && <Chip size="small" color="warning" label="Not saved" />}
        {!dirty && draft.changed && <Chip size="small" color="info" label="Saved, not published" />}
        {!dirty && !draft.changed && draft.publishedAt && <Chip size="small" color="success" label="Published" />}
        <Button onClick={() => setPreviewOpen(true)}>Preview</Button>
        <Button onClick={() => setContent(draft.content)} disabled={!dirty || save.isPending}>
          Discard changes
        </Button>
        <Button variant="outlined" onClick={() => save.mutate()} disabled={!dirty || save.isPending}>
          Save
        </Button>
        <Button variant="contained" onClick={() => setPublishOpen(true)} disabled={dirty || !draft.changed}>
          Publish
        </Button>
      </Stack>
      <Typography variant="body2" color="text.secondary">
        The logo and the title link to the home page. Whatever is not set, or is hidden, shows as the website shows it today. Nothing changes for visitors until you publish.
      </Typography>
      {notice && !dirty && <Alert severity="info" onClose={() => setNotice(null)}>{notice}</Alert>}
      {isStale(save.error) && (
        <Alert severity="warning" action={<Button color="inherit" onClick={() => { save.reset(); void query.refetch().then((r) => r.data && setContent(r.data.content)); }}>Reload</Button>}>
          Someone else changed the header and footer. Reload to see their version; your changes here are lost.
        </Alert>
      )}
      {isForbidden(save.error) && <Alert severity="error">Only an admin can delete a published item. Hide it instead, or ask an admin.</Alert>}
      {save.isError && !isStale(save.error) && !isForbidden(save.error) && (
        <Alert severity="error">
          {Object.keys(fields).length > 0 ? (
            <>
              Some fields need attention:
              <ul style={{ margin: 0 }}>
                {Object.entries(fields).map(([k, m]) => (
                  <li key={k}>
                    {fieldLabel(k)}: {m}
                  </li>
                ))}
              </ul>
            </>
          ) : (
            messageOf(save.error)
          )}
        </Alert>
      )}
      <ChromePartEditor part="header" value={content.header} onChange={(header) => setContent({ ...content, header })} publishedIds={publishedIds} isAdmin={isAdmin} error={error} />
      <ChromePartEditor part="footer" value={content.footer} onChange={(footer) => setContent({ ...content, footer })} publishedIds={publishedIds} isAdmin={isAdmin} error={error} />
      <ChromePreview content={content} open={previewOpen} onClose={() => setPreviewOpen(false)} />
      <PublishChromeDialog
        draft={draft}
        open={publishOpen}
        onClose={() => setPublishOpen(false)}
        onPublished={(d) => {
          apply(d);
          setPublishOpen(false);
          setNotice('Published. Visitors see the new header and footer on their next page view.');
        }}
      />
    </Stack>
  );
}
