import Box from '@mui/material/Box';
import Card from '@mui/material/Card';
import CardActionArea from '@mui/material/CardActionArea';
import CardContent from '@mui/material/CardContent';
import Chip from '@mui/material/Chip';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import DescriptionOutlined from '@mui/icons-material/DescriptionOutlined';
import MovieOutlined from '@mui/icons-material/MovieOutlined';
import type { Media } from '../api/types';
import useAuthedImage from '../common/useAuthedImage';

/** A readable size: KB below a megabyte, MB above. */
export function sizeLabel(bytes: number): string {
  return bytes >= 1024 * 1024 ? `${(bytes / (1024 * 1024)).toFixed(1)} MB` : `${Math.round(bytes / 1024)} KB`;
}

/**
 * One file of the library, as a card that opens it. Uncleared files carry a warning (Requirement 9.6), and each card
 * shows its kind (layout spec, Requirement 13.18). Only images are fetched for the card: a video is not downloaded to
 * draw a thumbnail.
 */
export default function MediaThumb({ media, onOpen, selected }: { media: Media; onOpen: (m: Media) => void; selected?: boolean }) {
  const kind = media.kind ?? 'IMAGE';
  const image = kind === 'IMAGE';
  const src = useAuthedImage(image ? media.adminUrl : null);
  const name = (image ? media.altText : media.title) || media.originalName || `${kind === 'VIDEO' ? 'Video' : kind === 'DOCUMENT' ? 'Document' : 'Image'} ${media.id}`;
  const Icon = kind === 'VIDEO' ? MovieOutlined : DescriptionOutlined;
  return (
    <Card variant="outlined" sx={{ height: '100%', outline: selected ? 3 : 0, outlineColor: 'primary.main' }}>
      <CardActionArea onClick={() => onOpen(media)} aria-label={`Open ${name}`} sx={{ height: '100%' }}>
        <Box sx={{ height: 140, bgcolor: 'grey.100', display: 'flex', alignItems: 'center', justifyContent: 'center', overflow: 'hidden', color: 'text.secondary' }}>
          {image ? src && <Box component="img" src={src} alt="" sx={{ maxWidth: '100%', maxHeight: '100%', objectFit: 'contain' }} /> : <Icon sx={{ fontSize: 56 }} aria-hidden />}
        </Box>
        <CardContent sx={{ p: 1.5 }}>
          <Typography variant="body2" noWrap title={media.originalName ?? undefined}>
            {(!image && media.title) || media.originalName || name}
          </Typography>
          <Typography variant="caption" color="text.secondary">
            {media.width && media.height ? `${media.width} x ${media.height}, ` : ''}
            {sizeLabel(media.sizeBytes)}
          </Typography>
          <Stack direction="row" spacing={0.5} useFlexGap flexWrap="wrap" sx={{ mt: 1 }}>
            {kind !== 'IMAGE' && <Chip size="small" label={kind === 'VIDEO' ? 'Video' : 'PDF'} />}
            {media.copyrightCleared ? <Chip size="small" color="success" label="Cleared" /> : <Chip size="small" color="warning" label="Not cleared" />}
            {image && !media.altText && <Chip size="small" color="warning" variant="outlined" label="No alt text" />}
            {!image && !media.title && <Chip size="small" color="warning" variant="outlined" label="No title" />}
            {media.key && <Chip size="small" variant="outlined" label={`Key: ${media.key}`} />}
          </Stack>
        </CardContent>
      </CardActionArea>
    </Card>
  );
}
