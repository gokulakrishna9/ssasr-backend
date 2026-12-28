// Tests of browser/extract.js on small hand-written pages, in real Chrome (the same browser the generator uses).
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { after, before, test } from "node:test";
import { fileURLToPath } from "node:url";
import { chromium } from "playwright";

const here = path.dirname(fileURLToPath(import.meta.url));
const config = JSON.parse(fs.readFileSync(path.join(here, "../code-driven.json"), "utf8"));
const script = fs.readFileSync(path.join(here, "../browser/extract.js"), "utf8");
let browser;
let page;
before(async () => {
  browser = await chromium.launch({ channel: "chrome" });
  page = await browser.newPage();
});
after(async () => {
  await browser?.close();
});

async function extract(mainHtml) {
  await page.setContent(`<!doctype html><html><body><main>${mainHtml}</main></body></html>`);
  await page.addScriptTag({ content: script });
  return page.evaluate((cfg) => window.__seedExtract(cfg), { skipSelector: config.skip, groupSelector: config.group, subtitle: config.subtitle, codeDriven: config.codeDriven });
}
const blocksOf = (r) => r.atoms.filter((a) => a.kind === "text").flatMap((a) => a.blocks);
const texts = (node) => (node.type === "text" ? node.text : (node.content ?? []).map(texts).join(""));

test("paragraphs keep their text; whitespace collapses the way a browser collapses it", async () => {
  const r = await extract("<p>  Hello \n   world </p><p>Second</p>");
  assert.deepEqual(blocksOf(r).map(texts), ["Hello world", "Second"]);
  assert.deepEqual(r.uncovered, []);
});

test("bold, italic, underline and links become marks; a link keeps only its address", async () => {
  const r = await extract('<p>a <strong>b</strong> <em>c</em> <u>d</u> <a href="/x" target="_blank" class="k">e</a> <a href="https://doi.org/1">f</a></p>');
  const nodes = blocksOf(r)[0].content;
  const marks = Object.fromEntries(nodes.filter((n) => n.marks).map((n) => [n.text, n.marks]));
  assert.deepEqual(marks.b, [{ type: "bold" }]);
  assert.deepEqual(marks.c, [{ type: "italic" }]);
  assert.deepEqual(marks.d, [{ type: "underline" }]);
  assert.deepEqual(marks.e, [{ type: "link", attrs: { href: "/x" } }]);
  assert.deepEqual(marks.f, [{ type: "link", attrs: { href: "https://doi.org/1" } }]);
});

test("a link that is not allowed loses the link and keeps the text, with a note", async () => {
  const r = await extract('<p><a href="javascript:alert(1)">bad</a> <a href="#top">anchor</a> <a href="//evil.test/x">proto</a></p>');
  assert.equal(texts(blocksOf(r)[0]), "bad anchor proto");
  assert.ok(!JSON.stringify(blocksOf(r)).includes("link"));
  assert.equal(r.notes.length, 3);
});

test("a line break is a hard break and trailing breaks are dropped", async () => {
  const r = await extract("<p>one<br>two<br></p>");
  assert.deepEqual(blocksOf(r)[0].content.map((n) => n.type), ["text", "hardBreak", "text"]);
});

test("lists, with nesting", async () => {
  const r = await extract("<ul><li>a</li><li>b<ul><li>b1</li></ul></li></ul><ol start='3'><li><p>x</p></li></ol>");
  const [ul, ol] = blocksOf(r);
  assert.equal(ul.type, "bulletList");
  assert.equal(ul.content.length, 2);
  assert.deepEqual(ul.content[1].content.map((b) => b.type), ["paragraph", "bulletList"]);
  assert.equal(ol.type, "orderedList");
  assert.deepEqual(ol.attrs, { start: 3 });
});

test("headings keep their rendered level; a blockquote holds paragraphs; a rule is kept", async () => {
  const r = await extract("<h2>Two</h2><h4>Four</h4><blockquote><p>q</p></blockquote><hr>");
  assert.deepEqual(blocksOf(r).map((b) => b.type + (b.level ?? "")), ["heading2", "heading4", "blockquote", "horizontalRule"]);
});

test("the page subtitle is a paragraph in an atom of its own, marked as the subtitle", async () => {
  const r = await extract('<h6 data-card-exempt="page subtitle">Sub</h6><p>after</p>');
  assert.equal(blocksOf(r)[0].type, "paragraph");
  assert.equal(r.atoms[0].subtitle, true);
  assert.equal(r.atoms[1].subtitle, undefined);
});

test("an image becomes an image node that points at its file, with the rendered alt", async () => {
  const r = await extract('<p>x</p><img src="/ssasr-images/a%20b.jpg" alt="An image">');
  const image = blocksOf(r)[1].content[0];
  assert.deepEqual(image, { type: "image", attrs: { mediaRef: "/ssasr-images/a b.jpg" } });
  assert.deepEqual(r.images, [{ src: "/ssasr-images/a b.jpg", alt: "An image" }]);
});

test("hidden text is not content", async () => {
  const r = await extract('<p>shown</p><p style="display:none">hidden</p><p aria-hidden="true">aria</p><div hidden>h</div>');
  assert.deepEqual(blocksOf(r).map(texts), ["shown"]);
  assert.deepEqual(r.uncovered, []);
});

test("each card is one atom with its own group; loose paragraphs have no group", async () => {
  const r = await extract('<div><p>loose</p><div data-content-card><h2>Card</h2><p>in card</p></div><section><h2>S</h2><p>in section</p></section></div>');
  assert.deepEqual(r.atoms.map((a) => a.group === null ? "loose" : "group"), ["loose", "group", "group"]);
  assert.notEqual(r.atoms[1].group, r.atoms[2].group);
});

test("a block with a form, a button, a table or a researcher card is code-driven as a whole", async () => {
  const r = await extract(`
    <div data-content-card><h2>Form</h2><form><input></form></div>
    <div data-content-card><p>text</p><button>Go</button></div>
    <div class="MuiCard-root"><div class="MuiAvatar-root">AB</div><p>Name</p></div>
    <div data-content-card><p>plain text card</p></div>`);
  assert.deepEqual(r.atoms.map((a) => (a.kind === "code" ? a.name : "text")), ["form", "button", "researcher card", "text"]);
  assert.deepEqual(r.uncovered, []);
});

test("the title bar and the breadcrumb are not content, and the page title is the h1 of the title bar", async () => {
  const r = await extract(`<section data-card-exempt="title bar"><h1>The Title</h1><nav aria-label="breadcrumb"><ol><li>Home</li></ol></nav></section><p>body</p>`);
  assert.equal(r.title, "The Title");
  assert.deepEqual(blocksOf(r).map(texts), ["body"]);
  assert.deepEqual(r.uncovered, []);
});

test("text that no atom covered is reported", async () => {
  // text directly inside <main> is not part of any element the walker visits
  const r = await extract("stray words<p>covered</p>");
  assert.deepEqual(r.uncovered, ["stray words"]);
  assert.deepEqual(blocksOf(r).map(texts), ["covered"]);
});

test("an unknown element keeps its text and is reported", async () => {
  const r = await extract("<dl><dt>Term</dt><dd>Meaning</dd></dl>");
  assert.deepEqual(blocksOf(r).map(texts), ["Term", "Meaning"]);
  assert.ok(r.notes.some((n) => n.includes("<dl>")));
});

test("the same text is returned for the same page every time", async () => {
  const html = "<div data-content-card><h2>A</h2><p>b</p></div><p>c</p>";
  assert.deepEqual(await extract(html), await extract(html));
});

test("a table becomes a table with header cells, data cells and spans; the text is kept", async () => {
  const r = await extract(`<div class="MuiTableContainer-root"><table><caption>Cap</caption><thead><tr><th>Name</th><th colspan="2">Details</th></tr></thead>
    <tbody><tr><td>A <strong>b</strong></td><td><ul><li>x</li></ul></td><td></td></tr></tbody></table></div>`);
  const blocks = blocksOf(r);
  assert.deepEqual(blocks.map((b) => b.type), ["paragraph", "table"]);
  assert.equal(texts(blocks[0]), "Cap");
  const [head, body] = blocks[1].content;
  assert.deepEqual(head.content.map((c) => c.type), ["tableHeader", "tableHeader"]);
  assert.deepEqual(head.content[1].attrs, { colspan: 2 });
  assert.deepEqual(body.content.map((c) => c.type), ["tableCell", "tableCell", "tableCell"]);
  assert.equal(texts(body.content[0]), "A b");
  assert.equal(body.content[1].content[0].type, "bulletList");
  assert.deepEqual(body.content[2].content, [{ type: "paragraph" }]);
  assert.deepEqual(r.uncovered, []);
});
