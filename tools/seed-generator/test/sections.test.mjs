import assert from "node:assert/strict";
import { test } from "node:test";
import { buildSections, plainText } from "../lib/sections.mjs";

const text = (t, marks) => ({ type: "text", text: t, ...(marks ? { marks } : {}) });
const p = (t) => ({ type: "paragraph", content: [text(t)] });
const h = (level, t) => ({ type: "heading", level, content: [text(t)] });
const textAtom = (blocks, group = null) => ({ kind: "text", group, blocks });
const codeAtom = (name = "button", t = "x") => ({ kind: "code", group: null, name, text: t });

test("a heading starts a Section and becomes its heading", () => {
  const { sections } = buildSections([textAtom([h(2, "Motivation"), p("a"), p("b")], 1)]);
  assert.equal(sections.length, 1);
  assert.equal(sections[0].heading, "Motivation");
  assert.deepEqual(sections[0].body.content.map((b) => b.type), ["paragraph", "paragraph"]);
});

test("each card is its own Section, even without a heading", () => {
  const { sections } = buildSections([textAtom([p("one")], 1), textAtom([p("two")], 2)]);
  assert.equal(sections.length, 2);
  assert.equal(sections[0].heading, null);
});

test("loose atoms in a row form one unit, cut at every h1 or h2", () => {
  const { sections } = buildSections([textAtom([p("intro")]), textAtom([h(2, "A")]), textAtom([p("under A")]), textAtom([h(2, "B")])]);
  assert.deepEqual(sections.map((s) => s.heading), [null, "A", "B"]);
  assert.equal(sections[1].body.content.length, 1);
});

test("a heading-only Section gets one empty paragraph", () => {
  const { sections } = buildSections([textAtom([h(2, "Only a heading")])]);
  assert.deepEqual(sections[0].body, { type: "doc", content: [{ type: "paragraph" }] });
});

test("a card title (h3 to h6) at the start is the Section heading", () => {
  const { sections } = buildSections([textAtom([h(6, "Card title"), p("text")], 1)]);
  assert.equal(sections[0].heading, "Card title");
  assert.deepEqual(sections[0].body.content.map((b) => b.type), ["paragraph"]);
});

test("later h3 stays level 3 and h4 to h6 become level 4", () => {
  const { sections } = buildSections([textAtom([h(2, "Top"), h(3, "Three"), h(4, "Four"), h(6, "Six")], 1)]);
  assert.deepEqual(sections[0].body.content.map((b) => b.attrs.level), [3, 4, 4]);
});

test("a heading longer than 200 characters is kept in the text", () => {
  const long = "x".repeat(201);
  const { sections, notes } = buildSections([textAtom([h(2, long), p("a")], 1)]);
  assert.equal(sections[0].heading, null);
  assert.equal(sections[0].body.content[0].attrs.level, 3);
  assert.equal(notes.length, 1);
});

test("formatting in a Section heading is dropped and reported", () => {
  const heading = { type: "heading", level: 2, content: [text("Bold", [{ type: "bold" }]), text(" plain")] };
  const { sections, notes } = buildSections([textAtom([heading], 1)]);
  assert.equal(sections[0].heading, "Bold plain");
  assert.equal(notes.length, 1);
});

test("a page with no code-driven part has only TOP Sections, numbered 10, 20, 30", () => {
  const { sections, hasCodeContent } = buildSections([textAtom([p("a")], 1), textAtom([p("b")], 2), textAtom([p("c")], 3)]);
  assert.equal(hasCodeContent, false);
  assert.deepEqual(sections.map((s) => [s.placement, s.sortOrder]), [["TOP", 10], ["TOP", 20], ["TOP", 30]]);
});

test("text before the first code part is TOP, after the last is BOTTOM", () => {
  const { sections, interleaved, hasCodeContent, code } = buildSections([textAtom([p("a")], 1), codeAtom("form"), textAtom([p("b")], 2), textAtom([p("c")], 3)]);
  assert.equal(hasCodeContent, true);
  assert.deepEqual(sections.map((s) => [s.placement, s.sortOrder]), [["TOP", 10], ["BOTTOM", 10], ["BOTTOM", 20]]);
  assert.deepEqual(interleaved, []);
  assert.deepEqual(code.map((c) => c.name), ["form"]);
});

test("text between two code parts is BOTTOM and reported as interleaved", () => {
  const { sections, interleaved } = buildSections([codeAtom(), textAtom([h(2, "Between")], 1), codeAtom(), textAtom([p("after")], 2)]);
  assert.deepEqual(sections.map((s) => s.placement), ["BOTTOM", "BOTTOM"]);
  assert.deepEqual(interleaved, ["Between"]);
});

test("a page that starts with a code part has no TOP Sections", () => {
  const { sections } = buildSections([codeAtom(), textAtom([p("a")], 1)]);
  assert.deepEqual(sections.map((s) => s.placement), ["BOTTOM"]);
});

test("empty input gives no Sections", () => {
  const result = buildSections([]);
  assert.deepEqual(result.sections, []);
  assert.equal(result.hasCodeContent, false);
});

test("the text of a heading is joined without marks", () => {
  assert.equal(plainText({ content: [text("a"), { type: "hardBreak" }, text("b")] }), "a b");
});

test("the text is never changed", () => {
  const original = "  Odd   spacing \u00a0 and “quotes” – dashes.";
  const { sections } = buildSections([textAtom([p(original)], 1)]);
  assert.equal(sections[0].body.content[0].content[0].text, original);
});

test("the page subtitle is always a Section of its own, without a heading", () => {
  const { sections } = buildSections([{ kind: "text", group: 1, subtitle: true, blocks: [p("Sub")] }, textAtom([p("loose")]), textAtom([h(6, "Card"), p("x")], 2)]);
  assert.deepEqual(sections.map((s) => s.heading), [null, null, "Card"]);
  assert.equal(sections[0].body.content.length, 1);
  assert.equal(sections[1].body.content[0].content[0].text, "loose");
});
