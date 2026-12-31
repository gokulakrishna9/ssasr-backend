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
import type { Media, MediaKind } from '../api/types';
import { messageOf } from '../common/errors';
import MediaThumb from './MediaThumb';

const SIZE = 24;
const KIND_LABELS: Record<MediaKind, string> = { IMAGE: 'Images', VIDEO: 'Videos', DOCUMENT: 'Documents' };

/**
 * Search, filters, paging, and the cards. Used by the Media screen and the picker. A picker fixes `kind`; the Media
 * screen offers a kind filter (layout spec, Requirement 13.18).
 */
export default function MediaGrid({ onOpen, selectedId, kind }: { onOpen: (m: Media) => void; selectedId?: number | null; kind?: MediaKind }) {
  const [q, setQ] = useState('');
  const [cleared, setCleared] = useState<'all' | 'yes' | 'no'>('all');
  const [chosenKind, setChosenKind] = useState<MediaKind | 'all'>('all');
  const [page, setPage] = useState(0);
  const shownKind = kind ?? (chosenKind === 'all' ? null : chosenKind);
  const filter = { q: q.trim(), cleared: cleared === 'all' ? null : cleared === 'yes', kind: shownKind, page, size: SIZE };
  const list = useQuery({ queryKey: ['media-list', filter], queryFn: () => listMedia(filter), placeholderData: keepPreviousData });
  const pages = list.data ? Math.max(1, Math.ceil(list.data.totalElements / SIZE)) : 1;
  const noun = shownKind ? KIND_LABELS[shownKind].toLowerCase() : 'files';
  return (
    <Box>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ mb: 2 }}>
        <TextField label="Search name, alt text, caption or title" size="small" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} sx={{ minWidth: 280 }} />
        {!kind && (
          <TextField select label="Kind" size="small" value={chosenKind} onChange={(e) => { setChosenKind(e.target.value as MediaKind | 'all'); setPage(0); }} sx={{ minWidth: 160 }}>
            <MenuItem value="all">All kinds</MenuItem>
            {(Object.keys(KIND_LABELS) as MediaKind[]).map((k) => (
              <MenuItem key={k} value={k}>
                {KIND_LABELS[k]}
              </MenuItem>
            ))}
          </TextField>
        )}
        <TextField select label="Copyright" size="small" value={cleared} onChange={(e) => { setCleared(e.target.value as typeof cleared); setPage(0); }} sx={{ minWidth: 180 }}>
          <MenuItem value="all">All {noun}</MenuItem>
          <MenuItem value="yes">Cleared</MenuItem>
          <MenuItem value="no">Not cleared</MenuItem>
        </TextField>
      </Stack>
      {list.isError && <Alert severity="error">{messageOf(list.error)}</Alert>}
      {list.data && list.data.items.length === 0 && <Typography color="text.secondary">No {noun} match.</Typography>}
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
