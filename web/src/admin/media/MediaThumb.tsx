import Box from '@mui/material/Box';
import Card from '@mui/material/Card';
import CardActionArea from '@mui/material/CardActionArea';
import CardContent from '@mui/material/CardContent';
import Chip from '@mui/material/Chip';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import type { Media } from '../api/types';
import useAuthedImage from '../common/useAuthedImage';

/** One image of the library, as a card that opens it. Uncleared images carry a warning (Requirement 9.6). */
export default function MediaThumb({ media, onOpen, selected }: { media: Media; onOpen: (m: Media) => void; selected?: boolean }) {
  const src = useAuthedImage(media.adminUrl);
  const name = media.altText || media.originalName || `Image ${media.id}`;
  return (
    <Card variant="outlined" sx={{ height: '100%', outline: selected ? 3 : 0, outlineColor: 'primary.main' }}>
      <CardActionArea onClick={() => onOpen(media)} aria-label={`Open ${name}`} sx={{ height: '100%' }}>
        <Box sx={{ height: 140, bgcolor: 'grey.100', display: 'flex', alignItems: 'center', justifyContent: 'center', overflow: 'hidden' }}>
          {src && <Box component="img" src={src} alt="" sx={{ maxWidth: '100%', maxHeight: '100%', objectFit: 'contain' }} />}
        </Box>
        <CardContent sx={{ p: 1.5 }}>
          <Typography variant="body2" noWrap title={media.originalName ?? undefined}>
            {media.originalName ?? `Image ${media.id}`}
          </Typography>
          <Typography variant="caption" color="text.secondary">
            {media.width && media.height ? `${media.width} x ${media.height}, ` : ''}
            {Math.round(media.sizeBytes / 1024)} KB
          </Typography>
          <Stack direction="row" spacing={0.5} useFlexGap flexWrap="wrap" sx={{ mt: 1 }}>
            {media.copyrightCleared ? <Chip size="small" color="success" label="Cleared" /> : <Chip size="small" color="warning" label="Not cleared" />}
            {!media.altText && <Chip size="small" color="warning" variant="outlined" label="No alt text" />}
          </Stack>
        </CardContent>
      </CardActionArea>
    </Card>
  );
}