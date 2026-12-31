import { createSection } from '../api/endpoints';
import type { Placement } from '../api/types';
import type { WordResult } from './ImportWordDialog';

/**
 * Creates the Sections of a Word import (layout spec, Requirement 13.10): one with the whole text, or one per Word
 * heading 1 with that heading as the Section heading. Pressing the dialog's button is the Editor's save. Returns the
 * id of the first new Section.
 */
export async function createWordSections(tabId: number, placement: Placement, result: WordResult): Promise<number | null> {
  const parts = result.mode === 'split' ? result.imported.parts : [{ heading: null, doc: result.imported.doc }];
  let first: number | null = null;
  for (const part of parts) {
    const created = await createSection(tabId, { placement, heading: part.heading, body: part.doc, visible: true });
    first ??= created.section.id;
  }
  return first;
}

/** What the Editor should know after an import: the uploaded pictures to place, and those that were not uploaded. */
export function imageNotes(result: WordResult): string[] {
  const notes: string[] = [];
  if (result.uploaded.length > 0) {
    const names = result.uploaded.map((m) => m.originalName ?? `image ${m.id}`).join(', ');
    notes.push(`${result.uploaded.length} picture${result.uploaded.length === 1 ? ' was' : 's were'} uploaded to the media library, not cleared and not placed: ${names}. Place them with the image button, give them alt text, and ask an admin to clear them.`);
  }
  if (result.skipped.length > 0) notes.push(`Not uploaded: ${result.skipped.join('; ')}.`);
  return notes;
}
