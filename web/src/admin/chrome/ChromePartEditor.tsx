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
import type { ChromeHeight, ChromeTextStyle } from '../../cms/api/siteChrome';
import { getMedia } from '../api/endpoints';
import MediaPickerDialog from '../media/MediaPickerDialog';
import { PreviewComponentImage } from '../pages/PagePreview';
import { HEIGHT_LABELS, MAX_EXTRAS, MAX_TEXT, PART_LABELS, STYLE_LABELS, newItemId } from './model';
import type { PartName, StoredItem, StoredPart } from './model';

const HEIGHTS = Object.keys(HEIGHT_LABELS) as ChromeHeight[];
const STYLES = Object.keys(STYLE_LABELS) as ChromeTextStyle[];

/** A chosen image: a small picture, and what stops visitors from seeing it. */
function ChosenImage({ mediaId }: { mediaId: number }) {
  const media = useQuery({ queryKey: ['media', mediaId], queryFn: () => getMedia(mediaId) });
  const m = media.data;
  return (
    <Stack direction="row" spacing={1.5} alignItems="center" sx={{ minWidth: 0 }}>
      <PreviewComponentImage image={{ id: mediaId, kind: 'IMAGE', src: '' }} sx={{ height: 40, width: 'auto', maxWidth: 120, display: 'block' }} />
      <Box sx={{ minWidth: 0 }}>
        <Typography variant="body2" noWrap>
          {m ? m.originalName ?? `Image ${mediaId}` : `Image ${mediaId}`}
        </Typography>
        {m && !m.copyrightCleared && (
          <Typography variant="caption" color="warning.dark" component="p">
            Not cleared: it cannot be published until an admin clears it.
          </Typography>
        )}
        {m && !m.altText && (
          <Typography variant="caption" color="error" component="p">
            No alt text: give it one in the media library before publishing.
          </Typography>
        )}
      </Box>
    </Stack>
  );
}

function HeightSelect({ id, value, onChange }: { id: string; value: ChromeHeight; onChange: (h: ChromeHeight) => void }) {
  return (
    <TextField select id={id} label="Height" size="small" value={value} onChange={(e) => onChange(e.target.value as ChromeHeight)} sx={{ minWidth: 130 }}>
      {HEIGHTS.map((h) => (
        <MenuItem key={h} value={h}>
          {HEIGHT_LABELS[h]}
        </MenuItem>
      ))}
    </TextField>
  );
}

function ItemRow(props: {
  part: PartName;
  item: StoredItem;
  index: number;
  count: number;
  error?: (field: string) => string | undefined;
  canDelete: boolean;
  onChange: (item: StoredItem) => void;
  onMove: (delta: number) => void;
  onDelete: () => void;
  onChooseImage: () => void;
}) {
  const { part, item, index, count, onChange, onMove } = props;
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id: item.id });
  const name = `${PART_LABELS[part].toLowerCase()} item ${index + 1}`;
  const id = `${part}-${item.id}`;
  const at = `content.${part}.extras[${index}]`;
  const err = (f: string) => props.error?.(`${at}.${f}`);
  return (
    <Paper
      ref={setNodeRef}
      variant="outlined"
      data-chrome-item-editor={item.id}
      style={{ transform: CSS.Transform.toString(transform), transition, opacity: isDragging ? 0.6 : 1 }}
      sx={{ p: 1.5 }}
    >
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5} alignItems={{ md: 'flex-start' }}>
        <Stack direction="row" spacing={0} sx={{ flexShrink: 0 }}>
          <IconButton size="small" ref={setActivatorNodeRef} {...attributes} {...listeners} aria-label={`Drag ${name} to reorder; use arrow keys after pressing space`}>
            <DragIndicatorIcon fontSize="small" />
          </IconButton>
          <IconButton size="small" aria-label={`Move ${name} up`} onClick={() => onMove(-1)} disabled={index === 0}>
            <ArrowUpwardIcon fontSize="small" />
          </IconButton>
          <IconButton size="small" aria-label={`Move ${name} down`} onClick={() => onMove(1)} disabled={index === count - 1}>
            <ArrowDownwardIcon fontSize="small" />
          </IconButton>
        </Stack>
        <Stack spacing={1.5} sx={{ flex: 1, minWidth: 0 }}>
          {item.kind === 'TEXT' ? (
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
              <TextField
                id={`${id}-text`}
                label={`Text of ${name}`}
                size="small"
                value={item.text}
                onChange={(e) => onChange({ ...item, text: e.target.value })}
                inputProps={{ maxLength: MAX_TEXT }}
                error={Boolean(err('text'))}
                helperText={err('text') ?? `${item.text.length} of ${MAX_TEXT} characters`}
                sx={{ flex: 1 }}
              />
              <TextField select id={`${id}-style`} label="Style" size="small" value={item.style} onChange={(e) => onChange({ ...item, style: e.target.value as ChromeTextStyle })} sx={{ minWidth: 150 }}>
                {STYLES.map((s) => (
                  <MenuItem key={s} value={s}>
                    {STYLE_LABELS[s]}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
          ) : (
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} alignItems={{ sm: 'center' }}>
              <Box sx={{ flex: 1, minWidth: 0 }}>
                <ChosenImage mediaId={item.image} />
                {err('image') && (
                  <Typography variant="caption" color="error" component="p">
                    {err('image')}
                  </Typography>
                )}
              </Box>
              <Button size="small" onClick={props.onChooseImage}>
                Choose another image
              </Button>
              <HeightSelect id={`${id}-height`} value={item.height} onChange={(height) => onChange({ ...item, height })} />
            </Stack>
          )}
          <TextField
            id={`${id}-link`}
            label="Link (optional)"
            size="small"
            value={item.link ?? ''}
            onChange={(e) => onChange({ ...item, link: e.target.value })}
            error={Boolean(err('link'))}
            helperText={err('link') ?? 'A page of this site such as /contact, or an https, mailto or tel address.'}
          />
        </Stack>
        <Stack direction="row" alignItems="center" spacing={1} sx={{ flexShrink: 0 }}>
          <FormControlLabel control={<Switch checked={item.visible} onChange={(e) => onChange({ ...item, visible: e.target.checked })} />} label="Show" />
          <IconButton aria-label={`Delete ${name}`} onClick={props.onDelete} disabled={!props.canDelete} title={props.canDelete ? undefined : 'Only an admin can delete a published item. Hide it instead.'}>
            <DeleteOutlineIcon />
          </IconButton>
        </Stack>
      </Stack>
    </Paper>
  );
}

type PickTarget = { kind: 'logo' } | { kind: 'new' } | { kind: 'item'; id: string };

/**
 * One panel of the "Header and footer" screen (layout spec, Requirement 15.10): the Logo, the Title, and the
 * Extra_Items in order, with drag and drop, the keyboard and arrow buttons. Only an admin may delete an item that is
 * published; others may hide it.
 */
export default function ChromePartEditor({ part, value, onChange, publishedIds, isAdmin, error }: {
  part: PartName;
  value: StoredPart;
  onChange: (value: StoredPart) => void;
  publishedIds: ReadonlySet<string>;
  isAdmin: boolean;
  error?: (field: string) => string | undefined;
}) {
  const [picking, setPicking] = useState<PickTarget | null>(null);
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 4 } }), useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }));
  const label = PART_LABELS[part];
  const max = MAX_EXTRAS[part];
  const extras = value.extras;
  const setExtras = (next: StoredItem[]) => onChange({ ...value, extras: next });
  const move = (from: number, to: number) => to >= 0 && to < extras.length && setExtras(arrayMove(extras, from, to));
  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (!over || active.id === over.id) return;
    move(extras.findIndex((i) => i.id === active.id), extras.findIndex((i) => i.id === over.id));
  };
  const pick = (mediaId: number) => {
    if (!picking) return;
    if (picking.kind === 'logo') onChange({ ...value, logo: { image: mediaId, height: value.logo?.height ?? 'MEDIUM', visible: value.logo?.visible ?? true } });
    else if (picking.kind === 'new') setExtras([...extras, { kind: 'IMAGE', id: newItemId(), visible: true, image: mediaId, height: 'MEDIUM' }]);
    else setExtras(extras.map((i) => (i.id === picking.id && i.kind === 'IMAGE' ? { ...i, image: mediaId } : i)));
    setPicking(null);
  };
  const title = value.title ?? { text: '', visible: true };
  return (
    <Paper component="section" aria-label={label} variant="outlined" sx={{ p: 2 }}>
      <Typography variant="h6" component="h2" sx={{ mb: 2 }}>
        {label}
      </Typography>
      <Stack spacing={3}>
        <Box component="fieldset" sx={{ border: 0, p: 0, m: 0 }}>
          <Typography component="legend" variant="subtitle2" sx={{ mb: 1 }}>
            Logo
          </Typography>
          {value.logo ? (
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} alignItems={{ sm: 'center' }}>
              <Box sx={{ flex: 1, minWidth: 0 }}>
                <ChosenImage mediaId={value.logo.image} />
                {error?.(`content.${part}.logo.image`) && (
                  <Typography variant="caption" color="error" component="p">
                    {error(`content.${part}.logo.image`)}
                  </Typography>
                )}
              </Box>
              <Button size="small" onClick={() => setPicking({ kind: 'logo' })}>
                Choose another image
              </Button>
              <HeightSelect id={`${part}-logo-height`} value={value.logo.height} onChange={(height) => onChange({ ...value, logo: { ...value.logo!, height } })} />
              <FormControlLabel control={<Switch checked={value.logo.visible} onChange={(e) => onChange({ ...value, logo: { ...value.logo!, visible: e.target.checked } })} />} label={`Show the ${label.toLowerCase()} logo`} />
              <Button size="small" color="inherit" onClick={() => onChange({ ...value, logo: undefined })}>
                Use the built-in logo
              </Button>
            </Stack>
          ) : (
            <Stack direction="row" spacing={1.5} alignItems="center">
              <Typography variant="body2" color="text.secondary">
                {part === 'header' ? 'The built-in logo is shown.' : 'No logo.'}
              </Typography>
              <Button size="small" onClick={() => setPicking({ kind: 'logo' })}>
                Choose a logo
              </Button>
            </Stack>
          )}
        </Box>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} alignItems={{ sm: 'flex-start' }}>
          <TextField
            id={`${part}-title`}
            label={`${label} title`}
            size="small"
            value={title.text}
            onChange={(e) => onChange({ ...value, title: { ...title, text: e.target.value } })}
            inputProps={{ maxLength: MAX_TEXT }}
            error={Boolean(error?.(`content.${part}.title.text`))}
            helperText={error?.(`content.${part}.title.text`) ?? 'Optional, one line. It links to the home page.'}
            sx={{ flex: 1 }}
          />
          <FormControlLabel
            control={<Switch checked={title.visible} disabled={!title.text.trim()} onChange={(e) => onChange({ ...value, title: { ...title, visible: e.target.checked } })} />}
            label={`Show the ${label.toLowerCase()} title`}
          />
        </Stack>
        <Box>
          <Typography variant="subtitle2" component="h3" sx={{ mb: 1 }}>
            More items ({extras.length} of {max})
          </Typography>
          {error?.(`content.${part}.extras`) && (
            <Typography variant="caption" color="error" component="p">
              {error(`content.${part}.extras`)}
            </Typography>
          )}
          <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
            <SortableContext items={extras.map((i) => i.id)} strategy={verticalListSortingStrategy}>
              <Stack spacing={1}>
                {extras.map((item, index) => (
                  <ItemRow
                    key={item.id}
                    part={part}
                    item={item}
                    index={index}
                    count={extras.length}
                    error={error}
                    canDelete={isAdmin || !publishedIds.has(`${part}/${item.id}`)}
                    onChange={(next) => setExtras(extras.map((i) => (i.id === item.id ? next : i)))}
                    onMove={(delta) => move(index, index + delta)}
                    onDelete={() => setExtras(extras.filter((i) => i.id !== item.id))}
                    onChooseImage={() => setPicking({ kind: 'item', id: item.id })}
                  />
                ))}
              </Stack>
            </SortableContext>
          </DndContext>
          <Stack direction="row" spacing={1} sx={{ mt: 1 }}>
            <Button size="small" disabled={extras.length >= max} onClick={() => setExtras([...extras, { kind: 'TEXT', id: newItemId(), visible: true, text: '', style: 'SUBTITLE' }])}>
              Add text
            </Button>
            <Button size="small" disabled={extras.length >= max} onClick={() => setPicking({ kind: 'new' })}>
              Add image
            </Button>
          </Stack>
        </Box>
      </Stack>
      <MediaPickerDialog open={picking !== null} onClose={() => setPicking(null)} onPick={(m) => pick(m.id)} />
    </Paper>
  );
}
