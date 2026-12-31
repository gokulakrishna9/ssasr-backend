import { Suspense, useEffect, useState } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import IconButton from '@mui/material/IconButton';
import Menu from '@mui/material/Menu';
import MenuItem from '@mui/material/MenuItem';
import Skeleton from '@mui/material/Skeleton';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import ArrowDownwardIcon from '@mui/icons-material/ArrowDownward';
import ArrowDropDownIcon from '@mui/icons-material/ArrowDropDown';
import ArrowUpwardIcon from '@mui/icons-material/ArrowUpward';
import DragIndicatorIcon from '@mui/icons-material/DragIndicator';
import { DndContext, KeyboardSensor, PointerSensor, closestCenter, useSensor, useSensors } from '@dnd-kit/core';
import type { DragEndEvent } from '@dnd-kit/core';
import { SortableContext, arrayMove, sortableKeyboardCoordinates, useSortable, verticalListSortingStrategy } from '@dnd-kit/sortable';
import { CSS } from '@dnd-kit/utilities';
import { useMutation } from '@tanstack/react-query';
import { createSection, reorderSections } from '../api/endpoints';
import type { Placement, SectionView } from '../api/types';
import { fieldErrorsOf, messageOf } from '../common/errors';
import { componentTypes, findComponent } from '../../cms/components/registry';
import { EMPTY_DOC } from './drafts';
import type { SectionDraft } from './drafts';
import SectionEditor from './SectionEditor';
import ImportWordDialog from '../importers/ImportWordDialog';
import type { WordResult } from '../importers/ImportWordDialog';
import { createWordSections, imageNotes } from '../importers/wordSections';

/** Moves one id by `delta` places. */
export function moved(ids: number[], id: number, delta: number): number[] {
  const from = ids.indexOf(id);
  const to = from + delta;
  if (from < 0 || to < 0 || to >= ids.length) return ids;
  return arrayMove(ids, from, to);
}

function SortableSection(props: {
  section: SectionView;
  index: number;
  count: number;
  hasCodeContent: boolean;
  onMove: (id: number, delta: number) => void;
  onDraft: (id: number, d: SectionDraft | null) => void;
  onChanged: () => Promise<unknown>;
  expanded: boolean;
  disabled: boolean;
}) {
  const { section, index, count, onMove, disabled } = props;
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id: section.id, disabled });
  const name = section.heading || `section ${index + 1}`;
  const stop = (e: { stopPropagation: () => void }) => e.stopPropagation();
  const controls = (
    <Stack direction="row" spacing={0} onClick={stop} onFocus={stop}>
      <IconButton size="small" ref={setActivatorNodeRef} {...attributes} {...listeners} aria-label={`Drag ${name} to reorder; use arrow keys after pressing space`} disabled={disabled} onClick={stop}>
        <DragIndicatorIcon fontSize="small" />
      </IconButton>
      <IconButton size="small" aria-label={`Move ${name} up`} onClick={(e) => { stop(e); onMove(section.id, -1); }} disabled={disabled || index === 0}>
        <ArrowUpwardIcon fontSize="small" />
      </IconButton>
      <IconButton size="small" aria-label={`Move ${name} down`} onClick={(e) => { stop(e); onMove(section.id, 1); }} disabled={disabled || index === count - 1}>
        <ArrowDownwardIcon fontSize="small" />
      </IconButton>
    </Stack>
  );
  return (
    <Box ref={setNodeRef} style={{ transform: CSS.Transform.toString(transform), transition, opacity: isDragging ? 0.6 : 1 }} data-section-id={section.id}>
      <SectionEditor section={section} hasCodeContent={props.hasCodeContent} orderControls={controls} onDraft={props.onDraft} onChanged={props.onChanged} defaultExpanded={props.expanded} />
    </Box>
  );
}

/**
 * The sections of one placement of a tab, in order. Reordering (drag and drop, keyboard, or the arrow buttons) sends
 * the whole list at once (Requirement 6.1); the backend refuses a list that no longer matches (409).
 */
export default function SectionList({ tabId, placement, title, sections, hasCodeContent, onDraft, onChanged }: {
  tabId: number;
  placement: Placement;
  title: string;
  sections: SectionView[];
  hasCodeContent: boolean;
  onDraft: (id: number, d: SectionDraft | null) => void;
  onChanged: () => Promise<unknown>;
}) {
  const serverOrder = sections.map((s) => s.id);
  const [order, setOrder] = useState<number[]>(serverOrder);
  const [added, setAdded] = useState<number | null>(null);
  const [menuAnchor, setMenuAnchor] = useState<HTMLElement | null>(null);
  // The component type whose new-section dialog is open (layout spec, Requirement 11.9).
  const [newComponent, setNewComponent] = useState<string | null>(null);
  // new Sections from a Word document (layout spec, Requirement 13.10)
  const [wordOpen, setWordOpen] = useState(false);
  const [wordNotes, setWordNotes] = useState<string[]>([]);
  const wordCreate = useMutation({
    mutationFn: (result: WordResult) => createWordSections(tabId, placement, result),
    onSuccess: async (first) => {
      setWordOpen(false);
      if (first !== null) setAdded(first);
      await onChanged();
    },
  });
  const key = serverOrder.join(',');
  useEffect(() => setOrder(key ? key.split(',').map(Number) : []), [key]);
  const byId = new Map(sections.map((s) => [s.id, s]));
  const shown = order.map((id) => byId.get(id)).filter((s): s is SectionView => Boolean(s));

  const reorder = useMutation({
    mutationFn: (ids: number[]) => reorderSections(tabId, placement, ids),
    onSettled: () => onChanged(),
  });
  const add = useMutation({
    mutationFn: () => createSection(tabId, { placement, heading: null, body: EMPTY_DOC, visible: true }),
    onSuccess: async (c) => {
      setAdded(c.section.id);
      await onChanged();
    },
  });
  const apply = (ids: number[]) => {
    if (ids.join(',') === order.join(',')) return;
    setOrder(ids);
    reorder.mutate(ids);
  };
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 4 } }), useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }));
  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (over && active.id !== over.id) apply(arrayMove(order, order.indexOf(Number(active.id)), order.indexOf(Number(over.id))));
  };

  return (
    <Box component="section" aria-label={title}>
      <Typography variant="h6" component="h3" sx={{ mb: 1 }}>
        {title}
      </Typography>
      {reorder.isError && <Alert severity="error" sx={{ mb: 1 }}>{messageOf(reorder.error)} The list was reloaded.</Alert>}
      {add.isError && <Alert severity="error" sx={{ mb: 1 }}>{messageOf(add.error)}</Alert>}
      {shown.length === 0 && (
        <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
          No sections here yet.
        </Typography>
      )}
      <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
        <SortableContext items={order} strategy={verticalListSortingStrategy}>
          <Stack spacing={1}>
            {shown.map((s, i) => (
              <SortableSection
                key={s.id}
                section={s}
                index={i}
                count={shown.length}
                hasCodeContent={hasCodeContent}
                onMove={(id, delta) => apply(moved(order, id, delta))}
                onDraft={onDraft}
                onChanged={onChanged}
                expanded={s.id === added}
                disabled={reorder.isPending}
              />
            ))}
          </Stack>
        </SortableContext>
      </DndContext>
      <Button
        sx={{ mt: 1 }}
        onClick={(e) => setMenuAnchor(e.currentTarget)}
        disabled={add.isPending}
        aria-haspopup="menu"
        aria-expanded={menuAnchor ? 'true' : undefined}
        endIcon={<ArrowDropDownIcon />}
      >
        Add section {placement === 'BOTTOM' ? 'after the built-in parts' : ''}
      </Button>
      <Menu anchorEl={menuAnchor} open={Boolean(menuAnchor)} onClose={() => setMenuAnchor(null)}>
        <MenuItem
          onClick={() => {
            setMenuAnchor(null);
            add.mutate();
          }}
        >
          Text
        </MenuItem>
        {componentTypes.map((entry) => (
          <MenuItem
            key={entry.type}
            onClick={() => {
              setMenuAnchor(null);
              setNewComponent(entry.type);
            }}
          >
            {entry.label}
          </MenuItem>
        ))}
        <MenuItem
          onClick={() => {
            setMenuAnchor(null);
            setWordOpen(true);
          }}
        >
          Import Word document
        </MenuItem>
      </Menu>
      {wordNotes.map((n) => (
        <Alert key={n} severity="info" sx={{ mt: 1 }} onClose={() => setWordNotes((all) => all.filter((x) => x !== n))}>
          {n}
        </Alert>
      ))}
      <ImportWordDialog
        open={wordOpen}
        modes={['single', 'split']}
        busy={wordCreate.isPending}
        error={wordCreate.isError ? messageOf(wordCreate.error) : null}
        onClose={() => setWordOpen(false)}
        onImported={(result) => {
          setWordNotes(imageNotes(result));
          wordCreate.mutate(result);
        }}
      />
      {newComponent && (
        <NewComponentDialog
          type={newComponent}
          tabId={tabId}
          placement={placement}
          onClose={() => setNewComponent(null)}
          onCreated={async (id) => {
            setNewComponent(null);
            setAdded(id);
            await onChanged();
          }}
        />
      )}
    </Box>
  );
}

/** A new component section: its form first, because the backend stores only a complete configuration. */
function NewComponentDialog({ type, tabId, placement, onClose, onCreated }: {
  type: string;
  tabId: number;
  placement: Placement;
  onClose: () => void;
  onCreated: (id: number) => Promise<unknown>;
}) {
  const entry = findComponent(type);
  const [config, setConfig] = useState<unknown>(() => entry?.defaultConfig());
  const create = useMutation({
    mutationFn: () => createSection(tabId, { placement, heading: null, component: { type, config }, visible: true }),
    onSuccess: (c) => onCreated(c.section.id),
  });
  if (!entry) return null;
  const fields = fieldErrorsOf(create.error);
  const fieldError = Object.entries(fields)[0];
  return (
    <Dialog open onClose={onClose} maxWidth="md" fullWidth aria-labelledby="new-component-title">
      <DialogTitle id="new-component-title">New section: {entry.label}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          {create.isError && (
            <Alert severity="error">
              {fieldError ? `${fieldError[1]} (at ${fieldError[0].replace(/^component\.(config\.?)?/, '') || 'the component'})` : messageOf(create.error)}
            </Alert>
          )}
          <Suspense fallback={<Skeleton variant="rounded" height={160} />}>
            <entry.Form idPrefix={`new-${tabId}-${placement}`} value={config} onChange={setConfig} />
          </Suspense>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={() => create.mutate()} disabled={!entry.ready(config) || create.isPending}>
          {create.isPending ? 'Adding...' : 'Add section'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}