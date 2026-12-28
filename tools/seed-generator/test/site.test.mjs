import assert from "node:assert/strict";
import { test } from "node:test";
import { buildPageTree, checkTree, countByKind } from "../lib/site.mjs";

const navigationData = [
  { label: "Home", path: "/" },
  { label: "Research", path: "/current-research", subItems: [
    { label: "Projects", path: "/research-projects" },
    { label: "Study of UPE", path: "/current-research" },
  ] },
  { label: "BioPhoton", path: "/biophoton", subItems: [
    { label: "About", path: "/biophoton/about", subItems: [{ label: "History", path: "/biophoton/about/history" }] },
  ] },
];
const biophotonSections = [
  { id: "home", path: "/", items: [] },
  { id: "about", path: "/biophoton/about", items: [{ path: "/biophoton/about/history" }] },
];
const routes = ["/", "/current-research", "/research-projects", "/biophoton", "/biophoton/about/history", "/gallery"];

const pages = buildPageTree({ navigationData, biophotonSections, routes });
const byPath = Object.fromEntries(pages.filter((p) => p.path).map((p) => [p.path, p]));

test("a section root of BioPhoton is a GROUP and a repeated item is a LINK", () => {
  assert.equal(byPath["/biophoton/about"].kind, "GROUP");
  const link = pages.find((p) => p.kind === "LINK");
  assert.equal(link.path, null);
  assert.equal(link.linkTarget, "/current-research");
  assert.equal(link.parentPath, "/current-research");
  assert.deepEqual(countByKind(pages), { CONTENT: 6, GROUP: 1, LINK: 1 });
});

test("parents come before children, and sort order follows the menu in steps of 10", () => {
  const order = pages.map((p) => p.path);
  assert.ok(order.indexOf("/biophoton") < order.indexOf("/biophoton/about"));
  assert.ok(order.indexOf("/biophoton/about") < order.indexOf("/biophoton/about/history"));
  assert.deepEqual(["/", "/current-research", "/biophoton"].map((p) => byPath[p].sortOrder), [10, 20, 30]);
  assert.equal(pages.find((p) => p.kind === "LINK").sortOrder, 20);
  assert.equal(byPath["/biophoton/about/history"].parentPath, "/biophoton/about");
});

test("a route that is not in the menu is a top-level page that is not shown in the menu", () => {
  assert.equal(byPath["/gallery"].showInMenu, false);
  assert.equal(byPath["/gallery"].parentPath, null);
  assert.equal(byPath["/gallery"].menuLabel, null);
  assert.equal(byPath["/biophoton/about/history"].site, "BIOPHOTON");
  assert.equal(byPath["/research-projects"].site, "MAIN");
});

test("the tree matches the routes", () => {
  assert.deepEqual(checkTree(pages, routes), []);
});

test("a route without a page, and a page that is not a route, are reported", () => {
  const problems = checkTree(pages, [...routes, "/missing"].filter((r) => r !== "/gallery"));
  assert.ok(problems.some((m) => m.includes("/missing")));
  assert.ok(problems.some((m) => m.includes("/gallery")));
});