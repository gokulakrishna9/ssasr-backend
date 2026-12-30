import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import VideocamOffOutlined from '@mui/icons-material/VideocamOffOutlined';
import { mergeSx } from '../layout/sx';
import type { WithSx } from '../layout/types';

export interface VideoPlayerProps extends WithSx {
  /** Address of the video on this site. Missing until the video is uploaded: the player shows "Video missing". */
  src?: string | null;
  title: string;
}

/**
 * A video with the browser's controls. The site loads nothing from other sites, so a video that is not uploaded yet
 * has no address; its place shows a notice of the player's size instead (spec ssasr-single-image-and-layout,
 * Requirements 4.5 and 12.9).
 */
export default function VideoPlayer({ src, title, sx }: VideoPlayerProps) {
  return (
    <Box sx={mergeSx({ my: 2 }, sx)}>
      <Typography variant="h3" gutterBottom>
        {title}
      </Typography>
      {src ? (
        <Box
          component="video"
          controls
          src={src}
          aria-label={title}
          sx={{ width: '100%', maxWidth: '100%' }}
        />
      ) : (
        <Box
          role="img"
          aria-label={`Video missing: ${title}`}
          sx={{
            width: '100%',
            aspectRatio: '16 / 9',
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            gap: 1,
            bgcolor: 'action.hover',
            color: 'text.secondary',
            borderRadius: 1,
          }}
        >
          <VideocamOffOutlined fontSize="large" aria-hidden />
          <Typography variant="body2">Video missing</Typography>
        </Box>
      )}
    </Box>
  );
}
