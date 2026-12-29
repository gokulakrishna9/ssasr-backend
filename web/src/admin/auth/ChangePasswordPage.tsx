import { useState } from 'react';
import type { FormEvent } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Paper from '@mui/material/Paper';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { fieldErrorsOf, messageOf } from '../common/errors';
import { useAuth } from './AuthProvider';

export const MIN_PASSWORD = 12;

/** Shown instead of every admin screen while the account still has a temporary password (Requirement 4.9). */
export default function ChangePasswordPage() {
  const { changePassword, logout } = useAuth();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [repeat, setRepeat] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [fields, setFields] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const tooShort = next.length > 0 && next.length < MIN_PASSWORD;
  const mismatch = repeat.length > 0 && repeat !== next;

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setFields({});
    try {
      await changePassword(current, next);
    } catch (err) {
      setFields(fieldErrorsOf(err));
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Box sx={{ display: 'flex', justifyContent: 'center', pt: { xs: 4, sm: 10 } }}>
      <Paper sx={{ p: 4, width: '100%', maxWidth: 440 }}>
        <Typography variant="h5" component="h1" gutterBottom>
          Choose a new password
        </Typography>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Your account has a temporary password. Choose your own before you continue. Use at least {MIN_PASSWORD} characters.
        </Typography>
        <Box component="form" onSubmit={submit} noValidate>
          {error && (
            <Alert severity="error" sx={{ mb: 2 }} role="alert">
              {error}
            </Alert>
          )}
          <TextField label="Current password" type="password" autoComplete="current-password" fullWidth required margin="normal" value={current} onChange={(e) => setCurrent(e.target.value)} error={Boolean(fields.currentPassword)} helperText={fields.currentPassword} />
          <TextField label="New password" type="password" autoComplete="new-password" fullWidth required margin="normal" value={next} onChange={(e) => setNext(e.target.value)} error={tooShort || Boolean(fields.newPassword)} helperText={fields.newPassword ?? (tooShort ? `At least ${MIN_PASSWORD} characters` : ' ')} />
          <TextField label="Repeat the new password" type="password" autoComplete="new-password" fullWidth required margin="normal" value={repeat} onChange={(e) => setRepeat(e.target.value)} error={mismatch} helperText={mismatch ? 'The two passwords differ' : ' '} />
          <Box sx={{ display: 'flex', gap: 2, mt: 2 }}>
            <Button type="submit" variant="contained" disabled={busy || !current || next.length < MIN_PASSWORD || next !== repeat}>
              Change password
            </Button>
            <Button onClick={() => void logout()}>Sign out</Button>
          </Box>
        </Box>
      </Paper>
    </Box>
  );
}