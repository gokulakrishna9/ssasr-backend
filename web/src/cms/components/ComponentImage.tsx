import { createContext, useContext } from 'react';
import type { ComponentType } from 'react';
import Box from '@mui/material/Box';
import type { SxProps, Theme } from '@mui/material/styles';
import type { PublicMediaRef } from './carousel/presets';

export interface ComponentImageProps {
  image: PublicMediaRef;
  sx?: SxProps<Theme>;
  /** Used when the image has no alt text of its own. */
  fallbackAlt?: string;
}

/** On the website: the public file of a cleared image. */
function PublicImage({ image, sx, fallbackAlt = '' }: ComponentImageProps) {
  return <Box component="img" src={image.src} alt={image.alt ?? fallbackAlt} width={image.width} height={image.height} loading="lazy" draggable={false} sx={sx} />;
}

/**
 * How a component draws one of its images. The website draws the public file; the admin preview swaps in an image
 * that is fetched with the Editor's sign-in, because unsaved and uncleared images are not public.
 */
const ComponentImageContext = createContext<ComponentType<ComponentImageProps>>(PublicImage);
export const ComponentImageProvider = ComponentImageContext.Provider;

export default function ComponentImage(props: ComponentImageProps) {
  const Image = useContext(ComponentImageContext);
  return <Image {...props} />;
}
