import { useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Chip from '@mui/material/Chip';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import MenuItem from '@mui/material/MenuItem';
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
import Paper from '@mui/material/Paper';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { createUser, listUsers, updateUser } from '../api/endpoints';
import type { Role, User, UserChange } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import ConfirmDialog from '../common/ConfirmDialog';
import { fieldErrorsOf, messageOf } from '../common/errors';

/** A generated password, shown once (Requirement 4.7). It is not stored readable anywhere, so it cannot be shown again. */
function TemporaryPassword({ change, onClose }: { change: UserChange | null; onClose: () => void }) {
  const [copied, setCopied] = useState(false);
  const password = change?.temporaryPassword ?? '';
  return (
    <Dialog open={Boolean(change?.temporaryPassword)} onClose={onClose} aria-labelledby="temp-title" maxWidth="sm" fullWidth>
      <DialogTitle id="temp-title">Temporary password for {change?.user.displayName}</DialogTitle>
      <DialogContent>
        <Typography variant="body2" sx={{ mb: 2 }}>
          Give this password to {change?.user.email} in a safe way. It is shown only now. The account must choose its own password at the first sign-in.
        </Typography>
        <TextField label="Temporary password" value={password} fullWidth InputProps={{ readOnly: true, sx: { fontFamily: 'monospace' } }} onFocus={(e) => e.target.select()} />
      </DialogContent>
      <DialogActions>
        <Button
          onClick={() => {
            void navigator.clipboard?.writeText(password).then(() => setCopied(true));
          }}
        >
          {copied ? 'Copied' : 'Copy'}
        </Button>
        <Button variant="contained" onClick={onClose}>
          Done
        </Button>
      </DialogActions>
    </Dialog>
  );
}

function NewUserDialog({ open, onClose, onCreated }: { open: boolean; onClose: () => void; onCreated: (c: UserChange) => void }) {
  const [form, setForm] = useState({ email: '', displayName: '', role: 'EDITOR' as Role });
  const create = useMutation({ mutationFn: () => createUser({ ...form, email: form.email.trim(), displayName: form.displayName.trim() }), onSuccess: (c) => { setForm({ email: '', displayName: '', role: 'EDITOR' }); onCreated(c); } });
  const fields = fieldErrorsOf(create.error);
  return (
    <Dialog open={open} onClose={onClose} aria-labelledby="new-user-title" maxWidth="sm" fullWidth>
      <DialogTitle id="new-user-title">New user</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          {create.isError && !Object.keys(fields).length && <Alert severity="error">{messageOf(create.error)}</Alert>}
          <TextField label="Email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required error={Boolean(fields.email)} helperText={fields.email} />
          <TextField label="Name" value={form.displayName} onChange={(e) => setForm({ ...form, displayName: e.target.value })} required inputProps={{ maxLength: 100 }} error={Boolean(fields.displayName)} helperText={fields.displayName} />
          <TextField select label="Role" value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value as Role })} helperText="An editor edits pages, sections and images. An admin can also delete, clear images and manage users.">
            <MenuItem value="EDITOR">Editor</MenuItem>
            <MenuItem value="ADMIN">Admin</MenuItem>
          </TextField>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={() => create.mutate()} disabled={create.isPending || !form.email || !form.displayName}>
          Create
        </Button>
      </DialogActions>
    </Dialog>
  );
}

export default function UsersScreen() {
  const { session } = useAuth();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [creating, setCreating] = useState(false);
  const [shown, setShown] = useState<UserChange | null>(null);
  const [resetting, setResetting] = useState<User | null>(null);
  const list = useQuery({ queryKey: ['users', page, size], queryFn: () => listUsers(page, size), placeholderData: keepPreviousData });
  const change = useMutation({
    mutationFn: ({ id, body }: { id: number; body: Parameters<typeof updateUser>[1] }) => updateUser(id, body),
    onSuccess: async (c) => {
      setResetting(null);
      if (c.temporaryPassword) setShown(c);
      await queryClient.invalidateQueries({ queryKey: ['users'] });
    },
  });

  return (
    <Stack spacing={2}>
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
        <Typography variant="h4" component="h1">
          Users
        </Typography>
        <Button variant="contained" onClick={() => setCreating(true)}>
          New user
        </Button>
      </Box>
      {change.isError && <Alert severity="error">{messageOf(change.error)}</Alert>}
      {list.isError && <Alert severity="error">{messageOf(list.error)}</Alert>}
      <TableContainer component={Paper} variant="outlined">
        <Table size="small" aria-label="Users">
          <TableHead>
            <TableRow>
              <TableCell>Name</TableCell>
              <TableCell>Email</TableCell>
              <TableCell>Role</TableCell>
              <TableCell>Status</TableCell>
              <TableCell align="right">Actions</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {list.data?.items.map((u) => {
              const self = u.id === session.user?.id;
              return (
                <TableRow key={u.id} hover>
                  <TableCell>{u.displayName}</TableCell>
                  <TableCell>{u.email}</TableCell>
                  <TableCell>
                    <TextField
                      select
                      size="small"
                      value={u.role}
                      inputProps={{ 'aria-label': `Role of ${u.displayName}` }}
                      onChange={(e) => change.mutate({ id: u.id, body: { role: e.target.value as Role } })}
                      disabled={change.isPending}
                    >
                      <MenuItem value="EDITOR">Editor</MenuItem>
                      <MenuItem value="ADMIN">Admin</MenuItem>
                    </TextField>
                  </TableCell>
                  <TableCell>
                    <Stack direction="row" spacing={0.5}>
                      {u.active ? <Chip size="small" color="success" label="Active" /> : <Chip size="small" label="Deactivated" />}
                      {u.mustChangePassword && <Chip size="small" variant="outlined" label="Temporary password" />}
                      {u.lockedUntil && new Date(u.lockedUntil) > new Date() && <Chip size="small" color="warning" label="Locked" />}
                    </Stack>
                  </TableCell>
                  <TableCell align="right">
                    <Stack direction="row" spacing={1} justifyContent="flex-end">
                      <Button size="small" onClick={() => setResetting(u)} disabled={change.isPending}>
                        Reset password
                      </Button>
                      <Button size="small" color={u.active ? 'error' : 'primary'} onClick={() => change.mutate({ id: u.id, body: { active: !u.active } })} disabled={change.isPending || self} title={self ? 'You cannot deactivate yourself' : undefined}>
                        {u.active ? 'Deactivate' : 'Activate'}
                      </Button>
                    </Stack>
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
        <TablePagination component="div" count={list.data?.totalElements ?? 0} page={page} rowsPerPage={size} rowsPerPageOptions={[20, 50, 100]} onPageChange={(_, p) => setPage(p)} onRowsPerPageChange={(e) => { setSize(Number(e.target.value)); setPage(0); }} />
      </TableContainer>
      <NewUserDialog open={creating} onClose={() => setCreating(false)} onCreated={(c) => { setCreating(false); setShown(c); void queryClient.invalidateQueries({ queryKey: ['users'] }); }} />
      <ConfirmDialog open={resetting !== null} title={`Reset the password of ${resetting?.displayName ?? ''}?`} confirmLabel="Reset password" busy={change.isPending} onConfirm={() => resetting && change.mutate({ id: resetting.id, body: { resetPassword: true } })} onClose={() => setResetting(null)}>
        A new temporary password is generated and every session of this user ends.
      </ConfirmDialog>
      <TemporaryPassword change={shown} onClose={() => setShown(null)} />
    </Stack>
  );
}