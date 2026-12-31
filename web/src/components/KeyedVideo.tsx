import useMediaByKey from '../cms/useMediaByKey';
import type { WithSx } from '../layout/types';
import VideoPlayer from './VideoPlayer';

/**
 * A video of the built-in pages, found by its Media_Key (layout spec, Requirement 12.9): the player once a cleared
 * video has the key, "Video missing" until then.
 */
export default function KeyedVideo({ mediaKey, title, sx }: WithSx & { mediaKey: string; title: string }) {
  const state = useMediaByKey(mediaKey);
  const media = state.status === 'ready' && state.media.kind === 'VIDEO' ? state.media : null;
  return <VideoPlayer title={title} media={media} loading={state.status === 'loading'} sx={sx} />;
}
