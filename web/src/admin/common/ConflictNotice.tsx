import Alert from '@mui/material/Alert';
import AlertTitle from '@mui/material/AlertTitle';
import Button from '@mui/material/Button';
import TextField from '@mui/material/TextField';

/**
 * A save was refused because someone else changed the record (409, Requirement 9.9). Reload shows their version; the
 * Editor's own text stays here to copy from until it is dismissed.
 */
export default function ConflictNotice({ yourText, onReload, onDismiss }: { yourText: string; onReload: () => void; onDismiss: () => void }) {
  return (
    <Alert severity="warning" sx={{ my: 2 }} role="alert" action={<Button onClick={onDismiss}>Dismiss</Button>}>
      <AlertTitle>Someone else changed this</AlertTitle>
      Your change was not saved, so nothing was lost on either side. Reload to see their version, then apply your change again.
      Your text is below to copy from.
      <TextField label="Your text" value={yourText} multiline minRows={3} maxRows={12} fullWidth sx={{ mt: 2, bgcolor: 'background.paper' }} InputProps={{ readOnly: true }} />
      <Button variant="contained" onClick={onReload} sx={{ mt: 2 }}>
        Reload
      </Button>
    </Alert>
  );
}