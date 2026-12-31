import type { VideoEntry } from "./types";

export const videos: VideoEntry[] = [
  {
    title: "Lab Tour",
    // Looked up by this key (KeyedVideo). "Video missing" shows until an ADMIN uploads the video, gives it this key
    // and clears it (layout spec, Requirement 12.9).
    mediaKey: "lab-tour",
  },
];
