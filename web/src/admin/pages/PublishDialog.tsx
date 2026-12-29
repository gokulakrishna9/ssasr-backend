import { useState } from 'react';
import Alert from '@mui/material/Alert';
import Checkbox from '@mui/material/Checkbox';
import CircularProgress from '@mui/material/CircularProgress';
import FormControlLabel from '@mui/material/FormControlLabel';
import List from '@mui/material/List';
import ListItem from '@mui/material/ListItem';
import Typography from '@mui/material/Typography';
import { useMutation, useQuery } from '@tanstack/react-query';
import { changeState, getPage } from '../api/endpoints';
import type { PageChange } from '../api/types';
import ConfirmDialog from '../common/ConfirmDialog';
import { fieldErrorsOf, messageOf } from '../common/errors';
import { fieldLabel } from './labels';

/**
 * Publishing (Requirement 6.8, 9.10). The Claim_List terms that visitors would see are listed first; publishing then
 * needs the confirmation box, which sends `acknowledgeClaims`. Images without alt text are named when the backend
 * refuses the publish.
 */
export default function PublishDialog({ pageId, open, onClose, onDone }: { pageId: number | null; open: boolean; onClose: () => void; onDone: (c: PageChange) => void }) {
  const [acknowledged, setAcknowledged] = useState(false);
  const detail = useQuery({ queryKey: ['page', pageId], queryFn: () => getPage(pageId as number), enabled: open && pageId !== null });
  const publish = useMutation({
    mutationFn: () => changeState(pageId as number, 'publish', { version: detail.data?.page.version, acknowledgeClaims: acknowledged }),
    onSuccess: (c) => {
      setAcknowledged(false);
      onDone(c);
    },
  });
  const warnings = detail.data?.warnings ?? [];
  const fields = fieldErrorsOf(publish.error);
  const altProblems = Object.entries(fields).filter(([k]) => k.startsWith('media.'));
  const close = () => {
    setAcknowledged(false);
    publish.reset();
    onClose();
  };
  return (
    <ConfirmDialog
      open={open}
      title={`Publish "${detail.data?.page.title ?? ''}"?`}
      confirmLabel="Publish"
      busy={publish.isPending}
      confirmDisabled={!detail.data || (warnings.length > 0 && !acknowledged)}
      onConfirm={() => publish.mutate()}
      onClose={close}
    >
      {detail.isLoading && <CircularProgress size={24} aria-label="Loading" />}
      {detail.data && warnings.length === 0 && <Typography>Visitors will see this page at {detail.data.page.path}.</Typography>}
      {warnings.length > 0 && (
        <>
          <Alert severity="warning" sx={{ mb: 1 }}>
            This page uses terms that need documented evidence before they appear in visitor text. Check each one, then confirm.
          </Alert>
          <List dense aria-label="Claim terms">
            {warnings.map((w, i) => (
              <ListItem key={i} sx={{ display: 'list-item', listStyleType: 'disc', ml: 3 }}>
                "{w.term}" in {fieldLabel[w.field] ?? w.field}
                {w.sectionId ? ` (section ${w.sectionId})` : ''}
              </ListItem>
            ))}
          </List>
          <FormControlLabel control={<Checkbox checked={acknowledged} onChange={(e) => setAcknowledged(e.target.checked)} />} label="I have checked these terms and the page may be published" />
        </>
      )}
      {altProblems.length > 0 && (
        <Alert severity="error" sx={{ mt: 1 }}>
          Add alt text to these images in the Media screen first:
          <ul style={{ margin: 0 }}>
            {altProblems.map(([k, m]) => (
              <li key={k}>{m}</li>
            ))}
          </ul>
        </Alert>
      )}
      {publish.isError && altProblems.length === 0 && <Alert severity="error" sx={{ mt: 1 }}>{fields.acknowledgeClaims ?? messageOf(publish.error)}</Alert>}
    </ConfirmDialog>
  );
}