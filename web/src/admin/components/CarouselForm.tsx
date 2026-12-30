import { useState } from 'react';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import FormControlLabel from '@mui/material/FormControlLabel';
import IconButton from '@mui/material/IconButton';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import Stack from '@mui/material/Stack';
import Switch from '@mui/material/Switch';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import ArrowDownwardIcon from '@mui/icons-material/ArrowDownward';
import ArrowUpwardIcon from '@mui/icons-material/ArrowUpward';
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutline';
import DragIndicatorIcon from '@mui/icons-material/DragIndicator';
import { DndContext, KeyboardSensor, PointerSensor, closestCenter, useSensor, useSensors } from '@dnd-kit/core';
import type { DragEndEvent } from '@dnd-kit/core';
import { SortableContext, arrayMove, sortableKeyboardCoordinates, useSortable, verticalListSortingStrategy } from '@dnd-kit/sortable';
import { CSS } from '@dnd-kit/utilities';
import { useQuery } from '@tanstack/react-query';
import {
  CAROUSEL_PRESETS,
  CAROUSEL_PRESET_NAMES,
  DEFAULT_INTERVAL_SECONDS,
  MAX_INTERVAL_SECONDS,
  MAX_SLIDES,
  MIN_INTERVAL_SECONDS,
} from '../../cms/components/carousel/presets';
import type { CarouselPreset, CarouselSlide, StoredCarouselConfig } from '../../cms/components/carousel/presets';
import type { ComponentFormProps } from '../../cms/components/registry';
import { getMedia } from '../api/endpoints';
import useAuthedImage from '../common/useAuthedImage';
import MediaPickerDialog from '../media/MediaPickerDialog';

const LINK_HELP = 'Optional. https://..., mailto:, tel: or a path on this site such as /contact.';

function Thumbnail({ mediaId }: { mediaId: number }) {
  const media = useQuery({ queryKey: ['media', mediaId], queryFn: () => getMedia(mediaId) });
  const src = useAuthedImage(media.data?.adminUrl);
  return (
    <Box sx={{ width: 96, flex: '0 0 96px' }}>
      {src ? (
        <Box component="img" src={src} alt={media.data?.altText ?? ''} sx={{ width: 96, height: 72, objectFit: 'cover', borderRadius: 1, display: 'block' }} />
      ) : (
        <Box sx={{ width: 96, height: 72, bgcolor: 'grey.200', borderRadius: 1 }} />
      )}
      {media.data && !media.data.copyrightCleared && (
        <Typography variant="caption" color="warning.dark" component="p" sx={{ lineHeight: 1.2, mt: 0.5 }}>
          Not cleared: visitors will not see it.
        </Typography>
      )}
      {media.data && !media.data.altText && (
        <Typography variant="caption" color="error" component="p" sx={{ lineHeight: 1.2, mt: 0.5 }}>
          No alt text: the page cannot be published.
        </Typography>
      )}
    </Box>
  );
}

interface RowProps {
  id: string;
  index: number;
  count: number;
  slide: CarouselSlide<number>;
  idPrefix: string;
  onChange: (slide: CarouselSlide<number>) => void;
  onMove: (delta: number) => void;
  onRemove: () => void;
}

function SlideRow({ id, index, count, slide, idPrefix, onChange, onMove, onRemove }: RowProps) {
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id });
  const name = `slide ${index + 1}`;
  return (
    <Paper ref={setNodeRef} variant="outlined" style={{ transform: CSS.Transform.toString(transform), transition, opacity: isDragging ? 0.6 : 1 }} sx={{ p: 1.5 }} data-slide-row="">
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} alignItems={{ sm: 'flex-start' }}>
        <Stack direction="row" spacing={0} alignItems="center">
          <IconButton size="small" ref={setActivatorNodeRef} {...attributes} {...listeners} aria-label={`Drag ${name} to reorder; use arrow keys after pressing space`}>
            <DragIndicatorIcon fontSize="small" />
          </IconButton>
          <Thumbnail mediaId={slide.image} />
        </Stack>
        <Stack spacing={1} sx={{ flex: 1, minWidth: 0 }}>
          <TextField
            id={`${idPrefix}-caption-${index}`}
            label={`Caption of ${name}`}
            size="small"
            value={slide.caption ?? ''}
            onChange={(e) => onChange({ ...slide, caption: e.target.value })}
            inputProps={{ maxLength: 300 }}
            helperText="Optional. Visitors read it under or over the image."
          />
          <TextField
            id={`${idPrefix}-link-${index}`}
            label={`Link of ${name}`}
            size="small"
            value={slide.link ?? ''}
            onChange={(e) => onChange({ ...slide, link: e.target.value })}
            inputProps={{ maxLength: 2000 }}
            helperText={LINK_HELP}
          />
        </Stack>
        <Stack direction="row" spacing={0}>
          <IconButton size="small" aria-label={`Move ${name} up`} onClick={() => onMove(-1)} disabled={index === 0}>
            <ArrowUpwardIcon fontSize="small" />
          </IconButton>
          <IconButton size="small" aria-label={`Move ${name} down`} onClick={() => onMove(1)} disabled={index === count - 1}>
            <ArrowDownwardIcon fontSize="small" />
          </IconButton>
          <IconButton size="small" aria-label={`Remove ${name}`} onClick={onRemove}>
            <DeleteOutlineIcon fontSize="small" />
          </IconButton>
        </Stack>
      </Stack>
    </Paper>
  );
}

/**
 * The editor of a carousel section (layout spec, Requirement 11.13 to 11.15): the preset, autoplay and its interval,
 * and the slides, picked from the media library and ordered by drag and drop, the keyboard or the arrow buttons.
 */
export default function CarouselForm({ value, onChange, idPrefix }: ComponentFormProps<StoredCarouselConfig>) {
  const [picking, setPicking] = useState(false);
  const slides = value.slides ?? [];
  // Stable ids for the sortable rows: the position is not stable while dragging, the media id may repeat.
  const ids = slides.map((s, i) => `${i}-${s.image}`);
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 4 } }), useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }));

  const setSlides = (next: CarouselSlide<number>[]) => onChange({ ...value, slides: next });
  const move = (from: number, to: number) => {
    if (to < 0 || to >= slides.length) return;
    setSlides(arrayMove(slides, from, to));
  };
  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (over && active.id !== over.id) move(ids.indexOf(String(active.id)), ids.indexOf(String(over.id)));
  };
  const setPreset = (preset: CarouselPreset) => {
    const autoplay = CAROUSEL_PRESETS[preset].autoplayDefault;
    const { intervalSeconds: _unused, ...rest } = value;
    onChange({ ...rest, preset, autoplay, ...(autoplay && value.intervalSeconds ? { intervalSeconds: value.intervalSeconds } : {}) });
  };
  const setAutoplay = (autoplay: boolean) => {
    const { intervalSeconds, ...rest } = value;
    onChange({ ...rest, autoplay, ...(autoplay && intervalSeconds ? { intervalSeconds } : {}) });
  };
  const intervals = Array.from({ length: MAX_INTERVAL_SECONDS - MIN_INTERVAL_SECONDS + 1 }, (_, i) => MIN_INTERVAL_SECONDS + i);

  return (
    <Stack spacing={2} data-component-form="CAROUSEL">
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems={{ md: 'center' }}>
        <TextField select id={`${idPrefix}-preset`} label="Carousel type" value={value.preset} onChange={(e) => setPreset(e.target.value as CarouselPreset)} sx={{ minWidth: 320 }}>
          {CAROUSEL_PRESET_NAMES.map((p) => (
            <MenuItem key={p} value={p}>
              {CAROUSEL_PRESETS[p].label}
            </MenuItem>
          ))}
        </TextField>
        <FormControlLabel control={<Switch checked={value.autoplay} onChange={(e) => setAutoplay(e.target.checked)} />} label="Move on by itself" />
        {value.autoplay && (
          <TextField
            select
            id={`${idPrefix}-interval`}
            label="Seconds per slide"
            value={value.intervalSeconds ?? DEFAULT_INTERVAL_SECONDS}
            onChange={(e) => onChange({ ...value, intervalSeconds: Number(e.target.value) })}
            sx={{ minWidth: 160 }}
            helperText="Visitors can pause it; it stays still for visitors who ask for less motion."
          >
            {intervals.map((s) => (
              <MenuItem key={s} value={s}>
                {s}
              </MenuItem>
            ))}
          </TextField>
        )}
      </Stack>
      <Typography variant="subtitle2" component="h4">
        Slides ({slides.length} of at most {MAX_SLIDES})
      </Typography>
      {slides.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          Add at least one image.
        </Typography>
      )}
      <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
        <SortableContext items={ids} strategy={verticalListSortingStrategy}>
          <Stack spacing={1}>
            {slides.map((slide, i) => (
              <SlideRow
                key={ids[i]}
                id={ids[i]}
                index={i}
                count={slides.length}
                slide={slide}
                idPrefix={idPrefix}
                onChange={(s) => setSlides(slides.map((old, j) => (j === i ? s : old)))}
                onMove={(delta) => move(i, i + delta)}
                onRemove={() => setSlides(slides.filter((_, j) => j !== i))}
              />
            ))}
          </Stack>
        </SortableContext>
      </DndContext>
      <Box>
        <Button onClick={() => setPicking(true)} disabled={slides.length >= MAX_SLIDES}>
          Add an image
        </Button>
      </Box>
      <MediaPickerDialog
        open={picking}
        onClose={() => setPicking(false)}
        onPick={(m) => {
          setPicking(false);
          setSlides([...slides, { image: m.id }]);
        }}
      />
    </Stack>
  );
}
