import Box from '@mui/material/Box';
import Chip from '@mui/material/Chip';
import { NodeViewWrapper } from '@tiptap/react';
import type { NodeViewProps } from '@tiptap/react';
import { useQuery } from '@tanstack/react-query';
import { getMedia } from '../api/endpoints';
import useAuthedImage from '../common/useAuthedImage';

/** An image in the editor: the picture from the media library, its alt text, and a warning when it is not cleared. */
export default function MediaImageView({ node, selected }: NodeViewProps) {
  const id = typeof node.attrs.mediaId === 'number' ? node.attrs.mediaId : null;
  const media = useQuery({ queryKey: ['media', id], queryFn: () => getMedia(id as number), enabled: id !== null });
  const src = useAuthedImage(media.data?.adminUrl);
  return (
    <NodeViewWrapper as="span" style={{ display: 'inline-block', maxWidth: '100%', verticalAlign: 'top' }} data-media-id={id ?? ''}>
      <Box component="span" sx={{ display: 'inline-flex', flexDirection: 'column', gap: 0.5, p: 0.5, outline: selected ? 2 : 0, outlineColor: 'primary.main', borderRadius: 1 }}>
        {src ? (
          <Box component="img" src={src} alt={media.data?.altText ?? ''} sx={{ maxWidth: 320, maxHeight: 240, display: 'block' }} />
        ) : (
          <Box component="span" sx={{ width: 160, height: 100, bgcolor: 'grey.200', display: 'block' }} aria-label={media.isError ? 'Image not found' : 'Loading image'} />
        )}
        {media.data && !media.data.copyrightCleared && <Chip size="small" color="warning" label="Not cleared: hidden from visitors" />}
        {media.data && !media.data.altText && <Chip size="small" color="warning" label="No alt text: page cannot be published" />}
        {media.isError && <Chip size="small" color="error" label={`Image ${id ?? '?'} not found`} />}
      </Box>
    </NodeViewWrapper>
  );
}