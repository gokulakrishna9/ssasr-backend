import MenuItem from '@mui/material/MenuItem';
import TextField from '@mui/material/TextField';
import { useQuery } from '@tanstack/react-query';
import { allPages } from '../api/endpoints';
import type { PageView } from '../api/types';

/** Pages in tree order, indented by depth. A LINK cannot be a parent; the page itself and its descendants are left out. */
export function treeOptions(pages: PageView[], excludeId: number | null): { page: PageView; depth: number }[] {
  const children = new Map<number | null, PageView[]>();
  for (const p of pages) {
    const key = p.parentId;
    if (!children.has(key)) children.set(key, []);
    children.get(key)!.push(p);
  }
  for (const list of children.values()) list.sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id);
  const out: { page: PageView; depth: number }[] = [];
  const walk = (parent: number | null, depth: number) => {
    for (const p of children.get(parent) ?? []) {
      if (p.id === excludeId) continue; // and so its subtree
      if (p.kind !== 'LINK') out.push({ page: p, depth });
      if (depth < 20) walk(p.id, depth + 1);
    }
  };
  walk(null, 0);
  return out;
}

export default function ParentSelect({ value, onChange, excludeId = null, error }: { value: number | null; onChange: (id: number | null) => void; excludeId?: number | null; error?: string }) {
  const pages = useQuery({ queryKey: ['all-pages'], queryFn: allPages, staleTime: 30_000 });
  const options = pages.data ? treeOptions(pages.data, excludeId) : [];
  const known = value === null || options.some((o) => o.page.id === value);
  return (
    <TextField
      select
      label="Parent in the menu"
      value={known ? String(value ?? '') : ''}
      onChange={(e) => onChange(e.target.value === '' ? null : Number(e.target.value))}
      error={Boolean(error)}
      helperText={error ?? 'The menu item this page sits under.'}
      SelectProps={{ MenuProps: { PaperProps: { sx: { maxHeight: 420 } } } }}
    >
      <MenuItem value="">(top of the menu)</MenuItem>
      {options.map(({ page, depth }) => (
        <MenuItem key={page.id} value={String(page.id)} sx={{ pl: 2 + depth * 2 }}>
          {page.menuLabel} <span style={{ opacity: 0.6, marginLeft: 8 }}>{page.path.startsWith('/_link/') ? '' : page.path}</span>
        </MenuItem>
      ))}
    </TextField>
  );
}