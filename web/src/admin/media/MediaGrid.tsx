import { useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Grid from '@mui/material/Grid';
import MenuItem from '@mui/material/MenuItem';
import Pagination from '@mui/material/Pagination';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { listMedia } from '../api/endpoints';
import type { Media } from '../api/types';
import { messageOf } from '../common/errors';
import MediaThumb from './MediaThumb';

const SIZE = 24;

/** Search, a cleared filter, paging, and the cards. Used by the Media screen and the picker. */
export default function MediaGrid({ onOpen, selectedId }: { onOpen: (m: Media) => void; selectedId?: number | null }) {
  const [q, setQ] = useState('');
  const [cleared, setCleared] = useState<'all' | 'yes' | 'no'>('all');
  const [page, setPage] = useState(0);
  const filter = { q: q.trim(), cleared: cleared === 'all' ? null : cleared === 'yes', page, size: SIZE };
  const list = useQuery({ queryKey: ['media-list', filter], queryFn: () => listMedia(filter), placeholderData: keepPreviousData });
  const pages = list.data ? Math.max(1, Math.ceil(list.data.totalElements / SIZE)) : 1;
  return (
    <Box>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ mb: 2 }}>
        <TextField label="Search name, alt text or caption" size="small" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} sx={{ minWidth: 280 }} />
        <TextField select label="Copyright" size="small" value={cleared} onChange={(e) => { setCleared(e.target.value as typeof cleared); setPage(0); }} sx={{ minWidth: 180 }}>
          <MenuItem value="all">All images</MenuItem>
          <MenuItem value="yes">Cleared</MenuItem>
          <MenuItem value="no">Not cleared</MenuItem>
        </TextField>
      </Stack>
      {list.isError && <Alert severity="error">{messageOf(list.error)}</Alert>}
      {list.data && list.data.items.length === 0 && <Typography color="text.secondary">No images match.</Typography>}
      <Grid container spacing={2}>
        {list.data?.items.map((m) => (
          <Grid item key={m.id} xs={6} sm={4} md={3} lg={2}>
            <MediaThumb media={m} onOpen={onOpen} selected={m.id === selectedId} />
          </Grid>
        ))}
      </Grid>
      {pages > 1 && <Pagination count={pages} page={page + 1} onChange={(_, p) => setPage(p - 1)} sx={{ mt: 2 }} />}
    </Box>
  );
}