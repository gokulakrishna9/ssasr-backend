// Layout check: loads every route at several viewports in real Chrome and records
// document height, horizontal overflow, and (when present) the Stage frame position.
//
// Usage:
//   npm run build
//   npm run layout:check                    (= node scripts/layout-check.mjs --serve --assert --leftnav collapsed)
//   node scripts/layout-check.mjs [--serve] [--base http://localhost:4173] [--out layout-report.json] [--viewports 1920x1080,375x667] [--assert] [--leftnav collapsed] [--chrome test]
//   npm run layout:check:chrome             (= ... --serve --assert --chrome test: the largest header and footer an Editor can publish)
// --serve starts `vite preview` on the port of --base, waits for it, and stops it when the check ends.
// Without --serve, start `npx vite preview --port 4173` yourself.
//
// Every context emulates prefers-reduced-motion, and a second pass per viewport loads each route with a history\n// index of 1 so the Back button is shown; --assert checks it adds no title-bar or document height.\n// --assert checks the measurements against requirements 10.2 to 10.4 and the 3.1 budgets, using
// scripts/layout-inventory.json (route -> class C/E, optional "exception"; "note" is informational and ignored; "backButtonWrap" accepts one extra title line from the Back button below 600px wide).
// It exits with code 1 and lists every failure.
import fs from "node:fs";
import path from "node:path";
import { spawn, spawnSync } from "node:child_process";
import { chromium } from "@playwright/test";

const FLAGS = new Set(["assert", "serve"]);
const argv = process.argv.slice(2);
const args = {};
for (let i = 0; i < argv.length; i++) {
  if (!argv[i].startsWith("--")) continue;
  const key = argv[i].slice(2);
  args[key] = FLAGS.has(key) ? true : argv[++i];
}
const ASSERT = args.assert === true;
// --leftnav collapsed (layout spec, Requirement 16.7): a third pass loads each page that has a left navigation, on the
// screens that show the panel, with the panel hidden (the stored choice set before each load).
const LEFTNAV_COLLAPSED = args.leftnav === "collapsed";
const LEFT_NAV_STORAGE_KEY = "ssasr.leftnav.collapsed";
const BASE = args.base ?? "http://localhost:4173";
const OUT = args.out ?? "layout-report.json";
// --chrome test (layout spec, Requirement 15.12): every page gets the largest header and footer an Editor can publish
// (a LARGE Logo, a 120-character Title, 4 header and 6 footer Extra_Items), served by a stub of the site-chrome API.
const CHROME_TEST = args.chrome === "test";
const TEST_IMAGE = fs.readFileSync(path.resolve("assets/images/logo.png"));
function testChrome() {
  const image = (id) => ({ id, kind: "IMAGE", src: `/api/v1/media/${id}`, alt: `Test image ${id}`, width: 300, height: 100 });
  const title = "Sri Sathya Sai Institute of Applied Spiritual Research, a test title that is exactly one hundred and twenty chars".slice(0, 120).padEnd(120, ".");
  const styles = ["TITLE", "SUBTITLE", "SMALL"];
  const heights = ["SMALL", "MEDIUM", "LARGE"];
  const items = (prefix, n) =>
    Array.from({ length: n }, (_, i) =>
      i % 3 === 1
        ? { kind: "IMAGE", id: `${prefix}${i}`, image: image(9100 + i), height: heights[i % 3], link: "/contact" }
        : { kind: "TEXT", id: `${prefix}${i}`, text: `${prefix === "h" ? "Header" : "Footer"} item ${i + 1}: ${"long label text ".repeat(7)}`.slice(0, 120), style: styles[i % 3], ...(i % 2 ? { link: "https://example.org/" } : {}) },
    );
  return {
    header: { logo: { image: image(9001), height: "LARGE" }, title: { text: title }, extras: items("h", 4) },
    footer: { logo: { image: image(9002), height: "LARGE" }, title: { text: title }, extras: items("f", 6) },
  };
}
async function newContext(options) {
  const context = await browser.newContext(options);
  if (CHROME_TEST) {
    const body = JSON.stringify(testChrome());
    await context.route("**/api/v1/site-chrome", (route) => route.fulfill({ status: 200, contentType: "application/json", body }));
    await context.route(/\/api\/v1\/media\/9\d{3}$/, (route) => route.fulfill({ status: 200, contentType: "image/png", body: TEST_IMAGE }));
  }
  return context;
}
const VIEWPORTS = (args.viewports ?? "1920x1080,2560x1440,3440x1440,1366x768,1024x768,768x1024,375x667")
  .split(",")
  .map((v) => v.split("x").map(Number))
  .map(([width, height]) => ({ width, height }));

const MAIN_ROUTES = [
  "/", "/about", "/members", "/research-projects", "/research-team", "/publications",
  "/current-research", "/biophoton-lab-setup", "/plant-electrophysiology", "/polyhouse", "/gallery", "/contact",
];

function biophotonRoutes() {
  const file = path.resolve("src/data/biophoton/navigation.ts");
  const source = fs.readFileSync(file, "utf8");
  const items = [...source.matchAll(/id: "[^"]+", label: "[^"]+", path: "([^"]+)", component:/g)].map((m) => m[1]);
  // Each former sub-page is a Tab of its section page (Requirement 17.13): /biophoton/about/history is measured as
  // /biophoton/about?tab=history, with the budget the sub-page had.
  const tabs = items.map((p) => `${p.slice(0, p.lastIndexOf("/"))}?tab=${p.slice(p.lastIndexOf("/") + 1)}`);
  return ["/biophoton", ...tabs];
}

const routes = [...MAIN_ROUTES, ...biophotonRoutes()];
// Main-app pages of the Research Section (the Research item and its sub-items in src/data/navigation.ts).
// Every /biophoton route belongs to the BioPhoton Section. Keep this list in step with the data.
const SECTION_ROUTES = new Set([
  "/current-research", "/research-projects", "/research-team", "/publications",
  "/biophoton-lab-setup", "/plant-electrophysiology", "/polyhouse",
]);

// --serve: start `vite preview` on the port of --base (default 4173), wait until it answers, stop it at exit.
let server = null;
function stopServer() {
  if (!server) return;
  const s = server;
  server = null;
  if (process.platform === "win32" && s.pid) spawnSync("taskkill", ["/pid", String(s.pid), "/T", "/F"], { stdio: "ignore" });
  else s.kill();
}
process.on("exit", stopServer);
process.on("SIGINT", () => process.exit(130));
process.on("SIGTERM", () => process.exit(143));

if (args.serve === true) {
  const port = new URL(BASE).port || "4173";
  const viteBin = path.resolve("node_modules/vite/bin/vite.js");
  server = spawn(process.execPath, [viteBin, "preview", "--port", port, "--strictPort"], { stdio: "ignore" });
  let exited = false;
  server.on("exit", () => { exited = true; });
  const deadline = Date.now() + 30000;
  let ready = false;
  while (!ready && !exited && Date.now() < deadline) {
    try {
      ready = (await fetch(BASE + "/")).ok;
    } catch {
      await new Promise((r) => setTimeout(r, 250));
    }
  }
  if (!ready) {
    console.error(`vite preview did not start on port ${port}${exited ? " (process exited; is the port in use or dist/ missing? run npm run build)" : " within 30s"}.`);
    process.exit(1);
  }
}

// Every context emulates reduced motion, so the page transition and menu motion are off and no
// measurement is taken mid-animation.
const browser = await chromium.launch({ channel: "chrome" });
const results = [];
/** Loads a route, waits for fonts and images, and returns its measurements. */
async function measureRoute(page, route) {
  await page.goto(BASE + route, { waitUntil: "networkidle" });
  await page.evaluate(async () => {
    // Wait for web fonts (Nunito) so heights are measured after the font swap.
    await document.fonts.ready;
    // Force lazy images to load so the measured height is final.
    document.querySelectorAll("img[loading=lazy]").forEach((img) => img.removeAttribute("loading"));
    await Promise.all([...document.images].map((img) => (img.complete ? null : new Promise((r) => { img.onload = img.onerror = r; }))));
  });
  return page.evaluate(() => {
    const de = document.documentElement;
    const stage = document.querySelector("[data-stage]");
    const rect = stage ? stage.getBoundingClientRect() : null;
    const visible = (sel) => {
      const el = document.querySelector(sel);
      if (!el) return null;
      const r = el.getBoundingClientRect();
      return { top: Math.round(r.top + window.scrollY), height: Math.round(r.height) };
    };
    return {
      docHeight: de.scrollHeight,
      docWidth: de.scrollWidth,
      clientWidth: de.clientWidth,
      hOverflow: de.scrollWidth > de.clientWidth,
      stage: rect ? { left: Math.round(rect.left), width: Math.round(rect.width), height: Math.round(rect.height), top: Math.round(rect.top + window.scrollY) } : null,
      header: visible("header"),
      // ssasr-left-nav: the Section navigation panel, when present.
      leftNav: (() => {
        const el = document.querySelector('nav[aria-label="Section navigation"]');
        return el ? { width: Math.round(el.getBoundingClientRect().width) } : null;
      })(),
      // F-004: on desktop (menu shown, not the drawer) the logo and every top-level link share one row.
      headerOneRow: (() => {
        const header = document.querySelector("header");
        const logo = header?.querySelector("img");
        const links = header ? [...header.querySelectorAll('nav[aria-label="main navigation"] > ul > li > a')] : [];
        if (!logo || links.length === 0) return null;
        const mid = (r) => (r.top + r.bottom) / 2;
        const logoMid = mid(logo.getBoundingClientRect());
        return links.every((a) => a.getClientRects().length === 1 && Math.abs(mid(a.getBoundingClientRect()) - logoMid) < 4);
      })(),
      footer: visible("footer"),
      // --chrome test: the published Title and the footer row are drawn
      chrome: {
        headerTitle: Boolean(document.querySelector("[data-header-title]")),
        footerRow: Boolean(document.querySelector("[data-footer-chrome]")),
        // every part of the footer row on one line: the middles of its children within 4 px of each other
        footerOneLine: (() => {
          const row = document.querySelector("[data-footer-chrome]");
          if (!row) return null;
          const mids = [...row.children].map((el) => { const b = el.getBoundingClientRect(); return (b.top + b.bottom) / 2; });
          return Math.max(...mids) - Math.min(...mids) < 4;
        })(),
      },
      titleBar: (() => {
        // The title bar is the section that holds the breadcrumb navigation (PageTitle).
        const el = document.querySelector("main section:has(nav[aria-label=breadcrumb])");
        if (!el) return null;
        const r = el.getBoundingClientRect();
        return { top: Math.round(r.top + window.scrollY), height: Math.round(r.height) };
      })(),
      backButtons: document.querySelectorAll('[data-testid="back-button"]').length,
      // Requirement 16: the buttons that hide and show the panel, and the small-screen "Section navigation" button.
      hideNavButton: Boolean(document.querySelector('button[aria-label="Hide section navigation"]')),
      showNavButton: Boolean(document.querySelector('button[aria-label="Show section navigation"]')),
      sectionNavButton: Boolean(document.querySelector("[data-section-nav-button] button")),
      backdrop: stage && stage.parentElement ? getComputedStyle(stage.parentElement).backgroundColor : getComputedStyle(document.body).backgroundColor,
    };
  });
}
for (const viewport of VIEWPORTS) {
  // Pass 1: every route is the first entry of the visit (direct entry), so there is no Back button.
  const context = await newContext({ viewport, reducedMotion: "reduce" });
  const page = await context.newPage();
  const direct = new Map();
  for (const route of routes) direct.set(route, await measureRoute(page, route));
  await context.close();
  // Pass 2: the same routes with a history index of 1, which React Router reads on load, so the
  // Back button is shown as it is after navigating from another page.
  const withBackContext = await newContext({ viewport, reducedMotion: "reduce" });
  await withBackContext.addInitScript(() => history.replaceState({ idx: 1, key: "layout-check", usr: null }, ""));
  const withBackPage = await withBackContext.newPage();
  for (const route of routes) {
    const withBack = await measureRoute(withBackPage, route);
    results.push({ route, viewport: `${viewport.width}x${viewport.height}`, ...direct.get(route), withBack });
  }
  await withBackContext.close();
  // Pass 3 (--leftnav collapsed): the pages that showed the panel, loaded with it hidden.
  const withPanel = results.filter((r) => r.viewport === `${viewport.width}x${viewport.height}` && r.leftNav);
  if (LEFTNAV_COLLAPSED && withPanel.length > 0) {
    const collapsedContext = await newContext({ viewport, reducedMotion: "reduce" });
    await collapsedContext.addInitScript((key) => window.localStorage.setItem(key, "true"), LEFT_NAV_STORAGE_KEY);
    const collapsedPage = await collapsedContext.newPage();
    for (const r of withPanel) r.collapsedNav = await measureRoute(collapsedPage, r.route);
    await collapsedContext.close();
  }
}
await browser.close();

fs.writeFileSync(OUT, JSON.stringify(results, null, 2));

stopServer();

console.log(`Report written to ${OUT} (${results.length} measurements)`);
// Table of document heights: one row per route, one column per viewport ("*" marks horizontal overflow).
const labels = VIEWPORTS.map((v) => `${v.width}x${v.height}`);
const routeWidth = Math.max(5, ...routes.map((r) => r.length));
console.log(`\nDocument height (px) per route and viewport:`);
console.log(["route".padEnd(routeWidth), ...labels.map((l) => l.padStart(10))].join("  "));
for (const route of routes) {
  const cells = labels.map((l) => {
    const r = results.find((x) => x.route === route && x.viewport === l);
    return (r ? `${r.docHeight}${r.hOverflow ? "*" : ""}` : "-").padStart(10);
  });
  console.log([route.padEnd(routeWidth), ...cells].join("  "));
}
const overflow = results.filter((r) => r.hOverflow);
console.log(`\nHorizontal overflow: ${overflow.length} measurement(s)`);
for (const r of overflow.slice(0, 20)) console.log(`  ${r.viewport} ${r.route} (${r.docWidth} > ${r.clientWidth})`);

if (ASSERT) {
  // With a published footer (--chrome test) the footer may be 200 px instead of 120, and a page may grow by what the
  // footer grew over its 108 px of today (at most 92 px), on top of its own budget (owner, D-1).
  const BUDGET = { stageWidth: 1920, stageHeight: 1080, header: 140, title: 100, footer: CHROME_TEST ? 200 : 120, extended: 2160 };
  const FOOTER_TODAY = 108;
  const footerGrowth = (m) => (CHROME_TEST && m.footer ? Math.max(0, Math.min(m.footer.height, BUDGET.footer) - FOOTER_TODAY) : 0);
  const inventory = JSON.parse(fs.readFileSync(path.resolve("scripts/layout-inventory.json"), "utf8"));
  const failures = [];
  const fail = (r, msg) => failures.push(`${r.viewport} ${r.route}: ${msg}`);
  /** Pages that get taller with the left navigation hidden (informational, --leftnav collapsed). */
  const tallerHidden = [];

  for (const route of routes) {
    if (!inventory[route]?.class) failures.push(`${route}: missing from scripts/layout-inventory.json`);
  }
  for (const r of results) {
    const entry = inventory[r.route] ?? {};
    // Back button (ssasr-page-transitions 8.1, 8.3): none on a direct entry, exactly one after in-site
    // navigation, and its appearance changes neither the title bar height nor the document height.
    if (r.backButtons !== 0) fail(r, `${r.backButtons} Back button(s) on a direct entry (expected 0)`);
    if (r.withBack) {
      if (r.withBack.backButtons !== 1) fail(r, `${r.withBack.backButtons} Back button(s) after in-site navigation (expected 1)`);
      // A "backButtonWrap" entry accepts one extra title line on phones (below 600px wide) only.
      const wrapAccepted = Boolean(entry.backButtonWrap) && Number(r.viewport.split("x")[0]) < 600;
      if (r.titleBar && r.withBack.titleBar && r.withBack.titleBar.height !== r.titleBar.height && !wrapAccepted) {
        fail(r, `title bar grows with the Back button (${r.titleBar.height}px -> ${r.withBack.titleBar.height}px)`);
      }
      if (r.withBack.docHeight !== r.docHeight && !wrapAccepted) fail(r, `document height changes with the Back button (${r.docHeight}px -> ${r.withBack.docHeight}px)`);
      if (r.withBack.hOverflow) fail(r, `horizontal overflow with the Back button (${r.withBack.docWidth} > ${r.withBack.clientWidth})`);
    }
    // Requirement 10.4: no horizontal scrollbar at any viewport.
    if (r.hOverflow) fail(r, `horizontal overflow (${r.docWidth} > ${r.clientWidth})`);
    const [w, h] = r.viewport.split("x").map(Number);
    // ssasr-left-nav 7.3: the 240px Section navigation is shown exactly on Section pages on Desktop
    // (wider than the 1024px header breakpoint) and never at 1024px and below.
    const desktop = w > 1024;
    const sectionPage = SECTION_ROUTES.has(r.route) || r.route === "/biophoton" || r.route.startsWith("/biophoton/");
    if (desktop && sectionPage && !r.leftNav) fail(r, "Section page has no left navigation");
    if (desktop && sectionPage && r.leftNav && r.leftNav.width !== 240) fail(r, `left navigation is ${r.leftNav.width}px wide (expected 240)`);
    if ((!desktop || !sectionPage) && r.leftNav) fail(r, "left navigation shown where it should not be");
    // Layout spec, Requirement 16: the panel has its hide button; small screens get the "Section navigation" button.
    if (desktop && r.leftNav && !r.hideNavButton) fail(r, 'left navigation has no "Hide section navigation" button');
    if (!desktop && sectionPage && !r.sectionNavButton) fail(r, 'no "Section navigation" button on a small screen');
    if ((desktop || !sectionPage) && r.sectionNavButton) fail(r, '"Section navigation" button shown where it should not be');
    // Requirement 16.7: hidden, the panel leaves no horizontal overflow and the page keeps its height budget. A page
    // may get taller, because pictures that fill a column grow with the freed width; that is listed, not failed.
    if (r.collapsedNav) {
      const c = r.collapsedNav;
      if (c.leftNav) fail(r, "left navigation still shown with the stored choice hidden");
      if (!c.showNavButton) fail(r, 'no "Show section navigation" button while the panel is hidden');
      if (c.hOverflow) fail(r, `horizontal overflow with the panel hidden (${c.docWidth} > ${c.clientWidth})`);
      if (w === BUDGET.stageWidth && h === BUDGET.stageHeight) {
        if (entry.class === "C" && c.docHeight > BUDGET.stageHeight + footerGrowth(c)) fail(r, `Compact page is ${c.docHeight}px with the panel hidden (max ${BUDGET.stageHeight + footerGrowth(c)})`);
        if (entry.class === "E" && c.docHeight > BUDGET.extended + footerGrowth(c) && !entry.exception) fail(r, `Extended page is ${c.docHeight}px with the panel hidden (max ${BUDGET.extended + footerGrowth(c)})`);
      }
      if (c.docHeight > r.docHeight) tallerHidden.push(`${r.viewport} ${r.route}: ${r.docHeight}px -> ${c.docHeight}px`);
    }
    // Requirement 15.12: with --chrome test, the test header and footer must be on the page.
    if (CHROME_TEST && (!r.chrome.headerTitle || !r.chrome.footerRow)) fail(r, "the test header or footer is not shown");
    // owner, D-1: on desktop (wider than the 1024 px header breakpoint) the footer row is one line
    if (CHROME_TEST && w > 1024 && r.chrome.footerOneLine === false) fail(r, "the footer row is more than one line");
    // F-004: logo and menu on one row wherever the desktop menu is shown (headerOneRow is null when the drawer is used).
    if (r.headerOneRow === false) fail(r, "header menu does not fit on one row beside the logo");

    if (w === BUDGET.stageWidth && h === BUDGET.stageHeight) {
      // Requirement 10.2: document height by class. An "exception" entry exempts an Extended route.
      if (entry.class === "C" && r.docHeight > BUDGET.stageHeight + footerGrowth(r)) fail(r, `Compact page is ${r.docHeight}px (max ${BUDGET.stageHeight + footerGrowth(r)})`);
      if (entry.class === "E" && r.docHeight > BUDGET.extended + footerGrowth(r) && !entry.exception) fail(r, `Extended page is ${r.docHeight}px (max ${BUDGET.extended + footerGrowth(r)})`);
      // Requirement 3.1 budgets.
      if (r.header && r.header.height > BUDGET.header) fail(r, `header ${r.header.height}px (max ${BUDGET.header})`);
      if (r.titleBar && r.titleBar.height > BUDGET.title) fail(r, `title bar ${r.titleBar.height}px (max ${BUDGET.title})`);
      if (r.footer && r.footer.height > BUDGET.footer) fail(r, `footer ${r.footer.height}px (max ${BUDGET.footer})`);
    }
    if (w > BUDGET.stageWidth) {
      // Requirement 10.3: Stage width, centering, and a non-white Backdrop.
      if (!r.stage) fail(r, "no [data-stage] element");
      else {
        if (r.stage.width !== BUDGET.stageWidth) fail(r, `Stage width ${r.stage.width} (expected ${BUDGET.stageWidth})`);
        const right = r.clientWidth - (r.stage.left + r.stage.width);
        if (Math.abs(r.stage.left - right) > 1) fail(r, `Stage not centered (left ${r.stage.left}, right ${right})`);
      }
      if (r.backdrop === "rgb(255, 255, 255)") fail(r, "Backdrop is white");
    }
  }

  if (LEFTNAV_COLLAPSED) {
    const measured = results.filter((r) => r.collapsedNav).length;
    console.log(`\nWith the left navigation hidden: ${measured} measurements; ${tallerHidden.length} get taller (informational):`);
    for (const t of tallerHidden) console.log(`  ${t}`);
  }
  if (failures.length) {
    console.error(`\nLayout assertions FAILED (${failures.length}):`);
    for (const f of failures) console.error(`  ${f}`);
    process.exit(1);
  }
  console.log(`\nLayout assertions passed (${results.length} measurements).`);
}
