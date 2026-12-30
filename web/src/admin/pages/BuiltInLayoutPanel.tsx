import { useState } from 'react';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Stack from '@mui/material/Stack';
import { useMutation } from '@tanstack/react-query';
import { interleavedPaths, tabKey } from '../../cms/builtInLayout';
import { setBuiltInLayout, setTabBuiltInLayout } from '../api/endpoints';
import type { PageView, TabDetailView } from '../api/types';
import ConfirmDialog from '../common/ConfirmDialog';
import { messageOf } from '../common/errors';

interface SwitchProps {
  /** "page" or "tab", used in the texts. */
  noun: 'page' | 'tab';
  enabled: boolean;
  interleaved: boolean;
  isAdmin: boolean;
  save: (enabled: boolean) => Promise<unknown>;
  onChanged: () => Promise<unknown>;
}

/** The setting itself, for a page (Requirement 14) or a tab made from a former sub-page (Requirement 17.10). */
function BuiltInLayoutSwitch({ noun, enabled, interleaved, isAdmin, save, onChanged }: SwitchProps) {
  const [confirming, setConfirming] = useState(false);
  const toggle = useMutation({ mutationFn: () => save(!enabled), onSuccess: () => onChanged() });
  if (!enabled) {
    if (!isAdmin) return null;
    return (
      <Stack direction="row" spacing={1} alignItems="center">
        <Button size="small" onClick={() => setConfirming(true)} disabled={toggle.isPending}>
          Show the built-in layout instead
        </Button>
        {toggle.isError && <Alert severity="error">{messageOf(toggle.error)}</Alert>}
        <ConfirmDialog open={confirming} title="Show the built-in layout?" confirmLabel="Show built-in layout" busy={toggle.isPending}
          onConfirm={() => { setConfirming(false); toggle.mutate(); }} onClose={() => setConfirming(false)}>
          Visitors then see the {noun} as it is built in code, not its sections. The sections stay and can still be edited.
        </ConfirmDialog>
      </Stack>
    );
  }
  return (
    <Alert
      severity="warning"
      action={
        isAdmin && !interleaved ? (
          <Button color="inherit" size="small" onClick={() => setConfirming(true)} disabled={toggle.isPending}>
            Show the sections
          </Button>
        ) : undefined
      }
    >
      {interleaved
        ? `This ${noun} mixes text and parts built in code, so the website keeps its built-in layout and text. Edits to its sections are saved but not shown.`
        : `The website shows the built-in layout and text of this ${noun}. Edits to its sections are saved; set their widths and styles, check them in the preview, and then let an admin switch the ${noun} to its sections.`}
      {isAdmin && !interleaved ? '' : !interleaved ? ' Only an admin can switch it.' : ''}
      {toggle.isError && <> {messageOf(toggle.error)}</>}
      <ConfirmDialog open={confirming} title={`Show this ${noun} from its sections?`} confirmLabel="Show the sections" busy={toggle.isPending}
        onConfirm={() => { setConfirming(false); toggle.mutate(); }} onClose={() => setConfirming(false)}>
        Visitors then see the sections of this {noun}, with their widths and card styles, instead of the built-in layout. Check the
        preview at desktop width first: the page should still fit a 1920 x 1080 screen where it did before.
      </ConfirmDialog>
    </Alert>
  );
}

/**
 * Whether the website shows this page's built-in layout or its sections (layout spec, Requirement 14). Editors see
 * the setting; only an ADMIN switches it, with a confirmation (14.4). The pages whose text sits between code-driven
 * parts always keep their built-in layout (14.5).
 */
export default function BuiltInLayoutPanel({ page, isAdmin, onChanged }: { page: PageView; isAdmin: boolean; onChanged: () => Promise<unknown> }) {
  if (page.kind !== 'CONTENT') return null;
  return (
    <BuiltInLayoutSwitch
      noun="page"
      enabled={Boolean(page.builtInLayout)}
      interleaved={interleavedPaths.has(page.path)}
      isAdmin={isAdmin}
      save={(enabled) => setBuiltInLayout(page.id, { version: page.version, enabled })}
      onChanged={onChanged}
    />
  );
}

/** The same setting for a tab that was a sub-page (Requirement 17.10). Tabs without a built-in page show nothing. */
export function TabBuiltInLayoutPanel({ pagePath, tab, isAdmin, onChanged }: { pagePath: string; tab: TabDetailView; isAdmin: boolean; onChanged: () => Promise<unknown> }) {
  if (typeof tab.builtInLayout !== 'boolean') return null;
  const interleaved = interleavedPaths.has(tabKey(pagePath, tab.slug));
  // Only tabs made from a sub-page have a built-in page to switch back to; the others never had one.
  if (!tab.builtInLayout && !tab.pageTitle) return null;
  return (
    <BuiltInLayoutSwitch
      noun="tab"
      enabled={tab.builtInLayout}
      interleaved={interleaved}
      isAdmin={isAdmin}
      save={(enabled) => setTabBuiltInLayout(tab.id, { version: tab.version, enabled })}
      onChanged={onChanged}
    />
  );
}
