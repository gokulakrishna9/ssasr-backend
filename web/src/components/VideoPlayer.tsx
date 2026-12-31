import Box from '@mui/material/Box';
import Skeleton from '@mui/material/Skeleton';
import Typography from '@mui/material/Typography';
import { mergeSx } from '../layout/sx';
import type { WithSx } from '../layout/types';
import MissingFileNotice from './MissingFileNotice';

/** A video that may be shown: its public address, and its title and poster when it has them. */
export interface PlayableVideo {
  src: string;
  title?: string;
  poster?: string;
}

export interface VideoPlayerProps extends WithSx {
  /** The video. Missing or null until it is uploaded and cleared: the player shows "Video missing". */
  media?: PlayableVideo | null;
  /** Address of the video on this site, when there is no `media` (kept for callers that know only the address). */
  src?: string | null;
  /** The heading above the player, and the name of the notice when the video is missing. */
  title: string;
  /** Hide the heading, for a component section whose heading is the section's. */
  showTitle?: boolean;
  /** The video is being looked up: its place is held, so the page does not move when it arrives. */
  loading?: boolean;
  /** Starts by itself, always muted (layout spec, Requirement 12.6). */
  autoplay?: boolean;
  loop?: boolean;
}

/**
 * A video with the browser's controls. The site loads nothing from other sites, so a video that is not uploaded and
 * cleared yet has no address; its place shows a notice of the player's size instead (layout spec, Requirements 4.5,
 * 12.6, 12.7 and 12.9).
 */
export default function VideoPlayer({ media, src, title, showTitle = true, loading = false, autoplay = false, loop = false, sx }: VideoPlayerProps) {
  const address = media?.src ?? src ?? null;
  const name = media?.title || title;
  return (
    <Box sx={mergeSx({ my: 2 }, sx)}>
      {showTitle && (
        <Typography variant="h3" gutterBottom>
          {title}
        </Typography>
      )}
      {loading ? (
        <Skeleton variant="rounded" sx={{ width: '100%', height: 'auto', aspectRatio: '16 / 9' }} data-testid="video-loading" />
      ) : address ? (
        <Box
          component="video"
          controls
          src={address}
          poster={media?.poster}
          aria-label={name}
          preload="metadata"
          // autoplay in browsers needs the sound off; playsInline keeps it in the page on phones
          autoPlay={autoplay}
          muted={autoplay}
          playsInline={autoplay}
          loop={loop}
          sx={{ display: 'block', width: '100%', maxWidth: '100%', borderRadius: 1, bgcolor: 'common.black' }}
        />
      ) : (
        <MissingFileNotice kind="video" title={name} />
      )}
    </Box>
  );
}
