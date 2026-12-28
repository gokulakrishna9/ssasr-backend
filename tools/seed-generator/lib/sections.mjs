// Turns the atoms read from one rendered page into Sections (design "Seed Generation", steps 2 to 4).
// Pure functions: no browser, no file access, so they are tested on their own.

export const MAX_HEADING = 200;

/** The plain text of a heading block; hard breaks become spaces. */
export function plainText(heading) {
  const parts = [];
  for (const node of heading.content ?? []) {
    if (node.type === "text") parts.push(node.text);
    else if (node.type === "hardBreak") parts.push(" ");
  }
  return parts.join("").replace(/\s+/g, " ").trim();
}

function hasFormatting(heading) {
  return (heading.content ?? []).some((n) => n.type === "text" && n.marks?.length);
}

/**
 * Groups atoms into units, then cuts text units into Sections.
 *  - A text atom from a card or a headed block (group set) is a unit of its own.
 *  - Loose text atoms that follow each other (headings, paragraphs between cards) form one unit.
 *  - A code atom is a unit that is left out.
 *  - Inside a unit a Section starts at every h1 or h2 (the heading becomes the Section heading), so one Section is one
 *    heading with its paragraph group. Content before the first heading is a Section without a heading.
 *  - A block that starts with an h3 to h6 (a card title) uses it as the Section heading as well.
 *  - Any other h3 stays level 3; h4, h5 and h6 become level 4 (the editor offers only 3 and 4).
 * Placement: units before the first code unit are TOP, units after the last are BOTTOM, units between two code units
 * are BOTTOM and listed as interleaved. A page with no code unit has only TOP sections.
 */
export function buildSections(atoms) {
  const notes = [];
  const units = [];
  for (const atom of atoms) {
    if (atom.kind === "code") {
      units.push({ kind: "code", name: atom.name, via: atom.via ?? null, text: atom.text });
      continue;
    }
    const last = units[units.length - 1];
    if (atom.group === null && last && last.kind === "text" && last.group === null) {
      last.blocks.push(...atom.blocks);
    } else {
      units.push({ kind: "text", group: atom.group, subtitle: atom.subtitle === true, blocks: [...atom.blocks] });
    }
  }

  const codeIndexes = units.flatMap((u, i) => (u.kind === "code" ? [i] : []));
  const firstCode = codeIndexes.length ? codeIndexes[0] : Infinity;
  const lastCode = codeIndexes.length ? codeIndexes[codeIndexes.length - 1] : -1;

  const sections = [];
  const interleaved = [];
  units.forEach((unit, index) => {
    if (unit.kind !== "text") return;
    const placement = index < firstCode ? "TOP" : "BOTTOM";
    const between = index > firstCode && index < lastCode;
    const cutUp = unit.subtitle ? [{ heading: null, body: { type: "doc", content: unit.blocks } }] : cut(unit.blocks, notes);
    for (const section of cutUp) {
      section.placement = placement;
      if (between) interleaved.push(section.heading ?? firstWords(section));
      sections.push(section);
    }
  });

  const counters = { TOP: 0, BOTTOM: 0 };
  for (const section of sections) section.sortOrder = (counters[section.placement] += 10);

  return {
    sections,
    code: units.filter((u) => u.kind === "code").map((u) => ({ name: u.name, via: u.via, text: u.text })),
    hasCodeContent: codeIndexes.length > 0,
    interleaved,
    notes,
  };
}

function cut(blocks, notes) {
  const out = [];
  let current = null;
  const open = () => {
    current = { heading: null, content: [] };
    out.push(current);
  };
  for (const block of blocks) {
    if (block.type === "heading") {
      if (block.level <= 2) {
        const text = plainText(block);
        if (text.length > MAX_HEADING) {
          // too long for a Section heading: keep it as a heading in the text, unchanged
          notes.push(`heading longer than ${MAX_HEADING} characters kept as a level 3 heading in the text: "${text.slice(0, 60)}..."`);
          if (!current) open();
          current.content.push(level(block, 3));
          continue;
        }
        if (current && (current.heading !== null || current.content.length > 0)) open();
        if (!current) open();
        if (hasFormatting(block)) notes.push(`formatting of the heading "${text.slice(0, 60)}" is not kept in a Section heading`);
        current.heading = text;
        continue;
      }
      if (!current) open();
      if (current.heading === null && current.content.length === 0) {
        // a card or block that starts with a title (h3 to h6): the title is the Section heading
        const text = plainText(block);
        if (text.length > 0 && text.length <= MAX_HEADING) {
          if (hasFormatting(block)) notes.push(`formatting of the heading "${text.slice(0, 60)}" is not kept in a Section heading`);
          current.heading = text;
          continue;
        }
      }
      current.content.push(level(block, block.level === 3 ? 3 : 4));
      continue;
    }
    if (!current) open();
    current.content.push(block);
  }
  return out
    .filter((s) => s.heading !== null || s.content.length > 0)
    .map((s) => ({ heading: s.heading, body: doc(s.content) }));
}

function level(block, n) {
  return { type: "heading", attrs: { level: n }, content: block.content };
}

/** A heading-only Section gets one empty paragraph, which is what the editor writes for an empty document. */
function doc(content) {
  return { type: "doc", content: content.length ? content : [{ type: "paragraph" }] };
}

function firstWords(section) {
  const text = [];
  const walk = (n) => {
    if (n.type === "text") text.push(n.text);
    for (const c of n.content ?? []) walk(c);
  };
  walk(section.body);
  return text.join(" ").slice(0, 60);
}