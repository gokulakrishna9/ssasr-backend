import { createContext, useContext } from 'react';
import type { ComponentType } from 'react';
import VideoPlayer from '../../../components/VideoPlayer';
import type { PublicMediaRef } from '../carousel/presets';

/** The configuration as stored (`V` = a media id) or as served (a public reference, or null when it may not be shown). */
export interface VideoConfig<V = PublicMediaRef | null> {
  video: V;
  autoplay: boolean;
  loop: boolean;
}

export type StoredVideoConfig = VideoConfig<number | null>;

export interface ComponentVideoProps {
  video: PublicMediaRef | null;
  title: string;
  autoplay: boolean;
  loop: boolean;
}

/** On the website: the public file, or "Video missing" when the video may not be shown (Requirement 12.7). */
function PublicVideo({ video, title, autoplay, loop }: ComponentVideoProps) {
  return (
    <VideoPlayer
      title={title}
      showTitle={false}
      media={video ? { src: video.src, title: video.title, poster: video.poster } : null}
      autoplay={autoplay}
      loop={loop}
      sx={{ my: 0 }}
    />
  );
}

/** How a component draws its video. The admin preview swaps in one that tells whether visitors will see it. */
const ComponentVideoContext = createContext<ComponentType<ComponentVideoProps>>(PublicVideo);
export const ComponentVideoProvider = ComponentVideoContext.Provider;

/** A video section (layout spec, Requirement 12.6): the browser's player, autoplay always muted, the poster when set. */
export default function VideoRenderer({ config, label }: { config: VideoConfig; label?: string }) {
  const Video = useContext(ComponentVideoContext);
  return <Video video={config.video ?? null} title={config.video?.title || label || 'Video'} autoplay={Boolean(config.autoplay)} loop={Boolean(config.loop)} />;
}
