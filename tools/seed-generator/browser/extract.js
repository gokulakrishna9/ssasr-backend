// Runs inside the page (Chrome). Reads the rendered main content of one route and returns "atoms":
//   { kind: "text", group, blocks }  text that becomes Section content (TipTap block nodes, heading levels still as rendered)
//   { kind: "code", group, name, text }  a code-driven part that is left out
// plus the text nodes that no atom covered ("uncovered") and the things that were dropped or unwrapped ("notes").
// It never rewrites text: whitespace is collapsed the way a browser collapses it, nothing else changes.
// Section building, placement and the report are done in Node (lib/sections.mjs), so they can be tested without a browser.
window.__seedExtract = function (config) {
  const INLINE_TAGS = new Set(["a", "span", "strong", "b", "em", "i", "u", "br", "small", "sup", "sub", "abbr", "mark", "code", "img", "cite", "q", "time", "s", "del", "ins", "label", "font"]);
  const BOLD = new Set(["strong", "b"]);
  const ITALIC = new Set(["em", "i", "cite"]);
  const LEAF_BLOCKS = new Set(["table", "h1", "h2", "h3", "h4", "h5", "h6", "p", "ul", "ol", "blockquote", "hr", "address", "pre", "dl", "figure"]);
  const SAFE_HREF = /^(https?:\/\/[^\s\\]+|mailto:[^\s\\]+|tel:[^\s\\]+|\/(?!\/)[^\s\\]*)$/i;

  const root = document.querySelector("main");
  if (!root) throw new Error("no <main> element");
  const consumed = new Set();
  const notes = new Map();
  const note = (text) => notes.set(text, (notes.get(text) || 0) + 1);
  const images = [];

  const skipSelector = config.skipSelector;
  const groupSelector = config.groupSelector;
  const codeSelectors = config.codeDriven;

  // ---- what is not content ----
  function isHidden(el) {
    if (el.hidden || el.getAttribute("aria-hidden") === "true") return true;
    const cs = getComputedStyle(el);
    if (cs.display === "none" || cs.visibility === "hidden") return true;
    // visually hidden text (screen-reader labels) is not what a Visitor sees
    if (cs.position === "absolute" && (cs.clip === "rect(0px, 0px, 0px, 0px)" || cs.clipPath === "inset(50%)") && parseInt(cs.width, 10) <= 1) return true;
    return false;
  }
  function skipped(el) {
    return el.matches(skipSelector) || isHidden(el);
  }

  // ---- code-driven detection ----
  function describe(el) {
    const cls = [...el.classList].filter((c) => /^Mui[A-Za-z]+-root$/.test(c)).map((c) => c.replace("-root", "")).join(".");
    const label = el.getAttribute("aria-label") || collapse(el.textContent || "").trim().slice(0, 30);
    return el.tagName.toLowerCase() + (cls ? "." + cls : "") + (label ? " \"" + label + "\"" : "");
  }
  /** The name of the code-driven part an element is or contains, and the element that matched. */
  function codeName(el) {
    for (const entry of codeSelectors) {
      if (el.matches(entry.selector)) return { name: entry.name, via: null };
    }
    for (const entry of codeSelectors) {
      const hit = el.querySelector(entry.selector);
      if (hit && !skipped(hit)) return { name: entry.name, via: describe(hit) };
    }
    return null;
  }
  function isCodeNow(el) {
    return codeSelectors.some((entry) => el.matches(entry.selector));
  }

  // ---- text helpers ----
  const collapse = (s) => s.replace(/[ \t\n\r\f]+/g, " ");
  function textNodesOf(el, out) {
    const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
    let n;
    while ((n = walker.nextNode())) {
      if (n.textContent.trim() && !hiddenAncestor(n, el)) out.push(n);
    }
    return out;
  }
  function hiddenAncestor(node, stopAt) {
    for (let e = node.parentElement; e && e !== stopAt && e !== root.parentElement; e = e.parentElement) {
      if (skipped(e)) return true;
    }
    return false;
  }
  function snippet(el) {
    return collapse(el.textContent || "").trim().slice(0, 90);
  }

  // ---- inline conversion ----
  function addText(out, text, marks) {
    if (!text) return;
    const last = out[out.length - 1];
    const same = (a, b) => JSON.stringify(a || []) === JSON.stringify(b || []);
    if (last && last.type === "text" && same(last.marks, marks)) {
      last.text += text;
    } else {
      const node = { type: "text", text };
      if (marks.length) node.marks = marks.map((m) => ({ ...m }));
      out.push(node);
    }
  }
  function hrefOf(a) {
    const href = a.getAttribute("href");
    if (href == null) return null;
    if (!SAFE_HREF.test(href.trim())) {
      note("link dropped (address not allowed): " + href.slice(0, 60));
      return null;
    }
    return href.trim();
  }
  function inlineInto(node, marks, out) {
    if (node.nodeType === 3) {
      consumed.add(node);
      addText(out, collapse(node.textContent), marks);
      return;
    }
    if (node.nodeType !== 1) return;
    const el = node;
    if (skipped(el)) return;
    const tag = el.tagName.toLowerCase();
    if (tag === "br") {
      out.push({ type: "hardBreak" });
      return;
    }
    if (tag === "img") {
      const image = imageNode(el);
      if (image) out.push(image);
      return;
    }
    if (tag === "svg") {
      note("decorative <svg> without text dropped");
      return;
    }
    let next = marks;
    if (BOLD.has(tag)) next = [...marks, { type: "bold" }];
    else if (ITALIC.has(tag)) next = [...marks, { type: "italic" }];
    else if (tag === "u") next = [...marks, { type: "underline" }];
    else if (tag === "a") {
      const href = hrefOf(el);
      if (href) next = [...marks, { type: "link", attrs: { href } }];
    } else if (!["span", "small", "abbr", "label", "q", "time", "font", "mark", "ins"].includes(tag)) {
      note("<" + tag + "> unwrapped (formatting not kept)");
    }
    // a link must not contain another link
    if (tag === "a" && marks.some((m) => m.type === "link") && next.length > marks.length) next = marks;
    for (const child of el.childNodes) inlineInto(child, next, out);
  }
  function imageNode(img) {
    const src = img.getAttribute("src") || "";
    if (!src || src.startsWith("data:")) {
      note("image without a file address dropped");
      return null;
    }
    let path;
    try {
      path = new URL(src, location.href).pathname;
    } catch {
      path = src.split(/[?#]/)[0]; // a page without a usable base address (a test page): a path stays a path
    }
    images.push({ src: decodeURIComponent(path), alt: img.getAttribute("alt") || "" });
    return { type: "image", attrs: { mediaRef: decodeURIComponent(path) } };
  }
  /** Trims the collapsed whitespace at the ends of a run and between nodes. Returns null for an empty run. */
  function tidy(nodes) {
    const out = [];
    for (const n of nodes) {
      if (n.type === "text") {
        let t = n.text;
        const prev = out[out.length - 1];
        if (!prev || prev.type === "hardBreak") t = t.replace(/^ /, "");
        else if (prev.type === "text" && prev.text.endsWith(" ")) t = t.replace(/^ /, "");
        if (t) out.push({ ...n, text: t });
      } else {
        out.push(n);
      }
    }
    while (out.length && out[out.length - 1].type === "hardBreak") out.pop();
    const last = out[out.length - 1];
    if (last && last.type === "text") {
      last.text = last.text.replace(/ $/, "");
      if (!last.text) out.pop();
    }
    return out.length ? out : null;
  }
  function inlineOf(nodes) {
    const out = [];
    for (const n of nodes) inlineInto(n, [], out);
    return tidy(out);
  }

  // ---- block conversion ----
  function isInline(node) {
    if (node.nodeType === 3) return true;
    if (node.nodeType !== 1) return false;
    const tag = node.tagName.toLowerCase();
    return INLINE_TAGS.has(tag) && !isCodeNow(node);
  }
  function paragraphOf(nodes) {
    const content = inlineOf(nodes);
    return content ? { type: "paragraph", content } : null;
  }
  /** Converts the children of a container to TipTap blocks, grouping loose inline content into paragraphs. */
  function blocksOfChildren(el, allowHeadings) {
    const blocks = [];
    let run = [];
    const flush = () => {
      if (run.length) {
        const p = paragraphOf(run);
        if (p) blocks.push(p);
        run = [];
      }
    };
    for (const child of el.childNodes) {
      if (child.nodeType === 1 && skipped(child)) continue;
      if (isInline(child)) {
        run.push(child);
      } else {
        flush();
        blocks.push(...blocksOfNode(child, allowHeadings));
      }
    }
    flush();
    return blocks;
  }
  function blocksOfNode(node, allowHeadings = true) {
    if (node.nodeType === 3) {
      const p = paragraphOf([node]);
      return p ? [p] : [];
    }
    if (node.nodeType !== 1 || skipped(node)) return [];
    const tag = node.tagName.toLowerCase();
    if (/^h[1-6]$/.test(tag)) {
      const content = inlineOf([...node.childNodes]);
      if (!content) return [];
      if (config.subtitle && node.matches(config.subtitle)) {
        // the page subtitle is an h6 only because of its typography variant; it is a line of text under the title
        return [{ type: "paragraph", content }];
      }
      if (!allowHeadings) {
        note("heading inside a list or quote kept as a paragraph");
        return [{ type: "paragraph", content }];
      }
      return [{ type: "heading", level: Number(tag[1]), content }];
    }
    if (tag === "p") {
      const p = paragraphOf([...node.childNodes]);
      return p ? [p] : [];
    }
    if (tag === "ul" || tag === "ol") return listOf(node);
    if (tag === "table") return tableOf(node);
    if (tag === "blockquote") {
      const inner = blocksOfChildren(node, false).filter((b) => b.type === "paragraph" || b.type === "bulletList" || b.type === "orderedList");
      return inner.length ? [{ type: "blockquote", content: inner }] : [];
    }
    if (tag === "hr") return [{ type: "horizontalRule" }];
    if (tag === "img") {
      const image = imageNode(node);
      return image ? [{ type: "paragraph", content: [image] }] : [];
    }
    if (tag === "svg") {
      note("decorative <svg> without text dropped");
      return [];
    }
    if (tag === "address" || tag === "figure" || tag === "figcaption" || tag === "div" || tag === "section" || tag === "article" || tag === "main" || tag === "header" || tag === "footer" || tag === "span" || tag === "pre") {
      return blocksOfChildren(node, allowHeadings);
    }
    // anything else (dl, details, ...): keep the text of its children, say so in the report
    note("<" + tag + "> unwrapped (structure not kept)");
    return blocksOfChildren(node, allowHeadings);
  }
  /** A table: rows of header and data cells. A cell holds paragraphs and lists. Spans over 1 are kept. */
  function tableOf(table) {
    const rows = [];
    for (const tr of table.querySelectorAll("tr")) {
      if (skipped(tr) || tr.closest("table") !== table) continue;
      const cells = [];
      for (const cell of tr.children) {
        const tag = cell.tagName.toLowerCase();
        if ((tag !== "td" && tag !== "th") || skipped(cell)) continue;
        let content = blocksOfChildren(cell, false).filter((b) => b.type === "paragraph" || b.type === "bulletList" || b.type === "orderedList" || (note("block inside a table cell dropped: " + b.type), false));
        if (!content.length) content = [{ type: "paragraph" }];
        const node = { type: tag === "th" ? "tableHeader" : "tableCell", content };
        const attrs = {};
        const colspan = parseInt(cell.getAttribute("colspan") || "1", 10);
        const rowspan = parseInt(cell.getAttribute("rowspan") || "1", 10);
        if (colspan > 1) attrs.colspan = Math.min(colspan, 20);
        if (rowspan > 1) attrs.rowspan = Math.min(rowspan, 20);
        if (Object.keys(attrs).length) node.attrs = attrs;
        cells.push(node);
      }
      if (cells.length) rows.push({ type: "tableRow", content: cells });
    }
    const caption = table.querySelector(":scope > caption");
    const blocks = [];
    if (caption) {
      const p = paragraphOf([...caption.childNodes]);
      if (p) blocks.push(p);
    }
    if (rows.length) blocks.push({ type: "table", content: rows });
    return blocks;
  }
  function listOf(list) {
    const items = [];
    for (const li of list.children) {
      if (skipped(li)) continue;
      const content = listItemContent(li);
      if (content.length) items.push({ type: "listItem", content });
    }
    if (!items.length) return [];
    const ordered = list.tagName.toLowerCase() === "ol";
    const node = { type: ordered ? "orderedList" : "bulletList", content: items };
    const start = ordered ? parseInt(list.getAttribute("start") || "1", 10) : 1;
    if (ordered && start !== 1 && Number.isFinite(start)) node.attrs = { start };
    return [node];
  }
  function listItemContent(li) {
    if (li.tagName.toLowerCase() !== "li") {
      // a stray child inside a list: keep its text as an item
      const p = paragraphOf([li]);
      return p ? [p] : [];
    }
    return blocksOfChildren(li, false).filter((b) => b.type === "paragraph" || b.type === "bulletList" || b.type === "orderedList" || (note("block inside a list item dropped: " + b.type), false));
  }

  // ---- walking the page ----
  const atoms = [];
  let groupCounter = 0;
  function isGroup(el) {
    if (el.matches(groupSelector)) return true;
    return el.tagName.toLowerCase() === "section" && !el.querySelector(groupSelector);
  }
  function pushAtom(el, group) {
    const code = codeName(el);
    if (code) {
      textNodesOf(el, []).forEach((n) => consumed.add(n));
      atoms.push({ kind: "code", group, name: code.name, via: code.via, text: snippet(el) });
      return;
    }
    const blocks = blocksOfNode(el, true);
    if (blocks.length) atoms.push({ kind: "text", group, blocks });
  }
  function visit(el) {
    if (skipped(el)) return;
    const tag = el.tagName.toLowerCase();
    if (config.subtitle && el.matches(config.subtitle)) {
      // the page subtitle is always a Section of its own, so the page can show it in its place (CmsPageRoute)
      const blocks = blocksOfNode(el, true);
      if (blocks.length) atoms.push({ kind: "text", group: ++groupCounter, subtitle: true, blocks });
      return;
    }
    if (isGroup(el)) {
      pushAtom(el, ++groupCounter);
      return;
    }
    if (isCodeNow(el)) {
      pushAtom(el, null);
      return;
    }
    if (LEAF_BLOCKS.has(tag) || tag === "img") {
      pushAtom(el, null);
      return;
    }
    // a loose container (div, Grid, Stack, ...): walk into it
    let run = [];
    const flush = () => {
      if (run.length) {
        const p = paragraphOf(run);
        if (p) atoms.push({ kind: "text", group: null, blocks: [p] });
        run = [];
      }
    };
    for (const child of el.childNodes) {
      if (child.nodeType === 1 && skipped(child)) continue;
      if (isInline(child)) {
        run.push(child);
      } else if (child.nodeType === 1) {
        flush();
        visit(child);
      }
    }
    flush();
  }
  for (const child of root.children) visit(child);

  // ---- text that no atom covered ----
  const uncovered = [];
  for (const n of textNodesOf(root, [])) {
    if (!consumed.has(n)) uncovered.push(collapse(n.textContent).trim().slice(0, 120));
  }

  const h1 = root.querySelector("section[data-card-exempt='title bar'] h1") || root.querySelector("h1");
  return {
    title: h1 ? collapse(h1.textContent).trim() : null,
    atoms,
    uncovered,
    images,
    notes: [...notes].map(([text, count]) => (count > 1 ? text + " (x" + count + ")" : text)),
  };
};
