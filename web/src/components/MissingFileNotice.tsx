import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import DescriptionOutlined from '@mui/icons-material/DescriptionOutlined';
import VideocamOffOutlined from '@mui/icons-material/VideocamOffOutlined';
import { mergeSx } from '../layout/sx';
import type { WithSx } from '../layout/types';

export interface MissingFileNoticeProps extends WithSx {
  kind: 'video' | 'document';
  /** The file's title, when it is known. */
  title?: string;
}

/**
 * The place of a video or document that is not uploaded, or not cleared, yet (layout spec, Requirements 12.7, 12.9
 * and 13): an icon and "Video missing" or "Document missing", at the size the player or viewer would have, so the
 * rest of the page keeps its place.
 */
export default function MissingFileNotice({ kind, title, sx }: MissingFileNoticeProps) {
  const label = kind === 'video' ? 'Video missing' : 'Document missing';
  const Icon = kind === 'video' ? VideocamOffOutlined : DescriptionOutlined;
  return (
    <Box
      role="img"
      aria-label={title ? `${label}: ${title}` : label}
      data-missing-file={kind}
      sx={mergeSx(
        {
          width: '100%',
          aspectRatio: kind === 'video' ? '16 / 9' : '4 / 3',
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          gap: 1,
          bgcolor: 'action.hover',
          color: 'text.secondary',
          borderRadius: 1,
          textAlign: 'center',
          px: 2,
        },
        sx,
      )}
    >
      <Icon fontSize="large" aria-hidden />
      <Typography variant="body2">{label}</Typography>
    </Box>
  );
}
