// CMS parity check (backend task 11.9): for every route, the text of the page when the CMS answers must equal the text of
// the built-in page. It loads each route twice in real Chrome:
//   - "built-in": every request to /api/ is refused, so the page shows its built-in content (the fallback);
//   - "CMS": the backend answers (seeded with the generator's pages.json).
// and compares the words of <main> and of the menu. Differences are listed; the exit code is 1 when there are any.
//
// Usage (the backend must be running and seeded; see ssasr-backend/README.md "Seed"):
//   node scripts/cms-parity.mjs --serve [--backend http://localhost:8080] [--base http://localhost:4173] [--out cms-parity.json]
// --serve builds the app into a temporary folder (the project's dist/ is left alone) with VITE_API_BASE_URL pointing at the
// backend, and serves it with `vite preview`. The browser calls the backend directly (the dev profile allows the origin
// http://localhost:4173), because the Vite preview proxy drops a few image responses under load on Windows.
// Without --serve, start the app yourself and pass --base.
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { spawn, spawnSync } from "node:child_process";
import { chromium } from "@playwright/test";

const FLAGS = new Set(["serve", "no-build"]);
const argv = process.argv.slice(2);
const args = {};
for (let i = 0; i < argv.length; i++) {
  if (!argv[i].startsWith("--")) continue;
  const key = argv[i].slice(2);
  args[key] = FLAGS.has(key) ? true : argv[++i];
}
const BASE = args.base ?? "http://localhost:4173";
const BACKEND = args.backend ?? "http://localhost:8080";
const OUT = args.out ?? "cms-parity.json";
const DIST = path.join(os.tmpdir(), "ssasr-parity-dist");
const only = args.only ? args.only.split(",") : null;
const routes = Object.keys(JSON.parse(fs.readFileSync(path.resolve("scripts/layout-inventory.json"), "utf8"))).filter((r) => !only || only.includes(r));
const viteBin = path.resolve("node_modules/vite/bin/vite.js");
// Pages that keep their built-in layout (src/cms/builtInLayout.ts) still ask the CMS, which says so in its answer;
// every other page must be answered, or the comparison is not valid.
const builtInLayout = new Set([...fs.readFileSync(path.resolve("src/cms/builtInLayout.ts"), "utf8").matchAll(/^\s+'(\/[^']*)',$/gm)].map((m) => m[1]));
const cmsRoutes = routes.filter((r) => !builtInLayout.has(r));

let server = null;
const stopServer = () => {
  if (!server?.pid) return;
  if (process.platform === "win32") spawnSync("taskkill", ["/pid", String(server.pid), "/T", "/F"], { stdio: "ignore" });
  else server.kill();
  server = null;
};
process.on("exit", stopServer);

if (args.serve === true) {
  if (args["no-build"] !== true) {
    const built = spawnSync(process.execPath, [viteBin, "build", "--outDir", DIST, "--emptyOutDir", "--logLevel", "warn"], {
      stdio: "inherit",
      env: { ...process.env, VITE_API_BASE_URL: `${BACKEND}/api/v1` },
    });
    if (built.status !== 0) process.exit(1);
  }
  const port = new URL(BASE).port || "4173";
  server = spawn(process.execPath, [viteBin, "preview", "--outDir", DIST, "--port", port, "--strictPort"], { stdio: "ignore" });
  const deadline = Date.now() + 30000;
  let ready = false;
  while (!ready && Date.now() < deadline) {
    try {
      ready = (await fetch(BASE + "/")).ok;
    } catch {
      await new Promise((r) => setTimeout(r, 250));
    }
  }
  if (!ready) {
    console.error("vite preview did not start");
    process.exit(1);
  }
}

// Both renders must not be the built-in page: without a CMS answer the check would compare the fallback with itself.
try {
  const probe = await fetch(`${BACKEND}/api/v1/navigation`);
  const tree = probe.ok ? await probe.json() : [];
  if (!Array.isArray(tree) || tree.length === 0) throw new Error(`answered ${probe.status} with an empty menu`);
} catch (e) {
  console.error(`The CMS backend at ${BACKEND} is not running or not seeded (${e.message}). Start it with SSASR_SEED=true first.`);
  process.exit(2);
}

const browser = await chromium.launch({ channel: "chrome" });

const viewport = { width: 1920, height: 1080 };
const builtInContext = await browser.newContext({ viewport, reducedMotion: "reduce" });
await builtInContext.route("**/api/**", (route) => route.abort());
await builtInContext.route(`${BACKEND}/**`, (route) => route.abort());
const cmsContext = await browser.newContext({ viewport, reducedMotion: "reduce" });
const builtIn = await builtInContext.newPage();
const cms = await cmsContext.newPage();
let cmsAnswers = 0;
cms.on("response", (r) => {
  if (r.url().includes("/api/v1/pages?") && r.status() === 200) cmsAnswers++;
});

async function read(page, route) {
  await page.goto(BASE + route, { waitUntil: "load" });
  // wait until the page is not a skeleton any more
  await page.waitForFunction(() => document.querySelector("main") && !document.querySelector("[data-testid='cms-loading']"), null, { timeout: 15000 });
  await page.evaluate(async () => {
    await document.fonts.ready;
    document.querySelectorAll("img[loading=lazy]").forEach((img) => img.removeAttribute("loading"));
    // images that are slow do not change the text; wait for them, but not for ever
    await Promise.race([
      Promise.all([...document.images].map((img) => (img.complete ? null : new Promise((r) => { img.onload = img.onerror = r; })))),
      new Promise((r) => setTimeout(r, 5000)),
    ]);
  });
  // What is compared is the text of the page body. The title bar (the title and the breadcrumb, which the built-in pages fill
  // in one by one) and the step numbers of a MUI Stepper are not part of a Section's text, so they are hidden before reading.
  await page.addStyleTag({ content: "section[data-card-exempt='title bar'], .MuiStepLabel-iconContainer { display: none !important; }" });
  return page.evaluate(() => ({
    heading: document.querySelector("main h1")?.textContent?.trim() ?? "",
    crumbs: document.querySelector("main nav[aria-label=breadcrumb]")?.textContent ?? "",
    main: document.querySelector("main")?.innerText ?? "",
    menu: document.querySelector("header")?.innerText ?? "",
    url: location.pathname + location.search,
    title: document.title,
    description: document.querySelector("meta[name=description]")?.getAttribute("content") ?? "",
    images: [...document.querySelectorAll("main img")].map((i) => i.getAttribute("src")),
  }));
}
// Words are compared without regard to capital letters: some built-in headings are shown in capitals by their style.
const words = (s) => s.toLowerCase().split(/\s+/).filter(Boolean);

function firstDifference(a, b) {
  const n = Math.min(a.length, b.length);
  let i = 0;
  while (i < n && a[i] === b[i]) i++;
  return { at: i, builtIn: a.slice(Math.max(0, i - 3), i + 8).join(" "), cms: b.slice(Math.max(0, i - 3), i + 8).join(" ") };
}

const results = [];
for (const route of routes) {
  const a = await read(builtIn, route);
  const b = await read(cms, route);
  const wa = words(a.main);
  const wb = words(b.main);
  const same = wa.length === wb.length && wa.every((w, i) => w === wb[i]);
  const result = {
    route,
    textSame: same,
    menuSame: a.menu === b.menu,
    urlSame: a.url === b.url,
    descriptionFromCms: b.description !== a.description,
    titleSame: a.title === b.title,
    headingSame: a.heading === b.heading,
    breadcrumbBuiltIn: a.crumbs,
    breadcrumbCms: b.crumbs,
    builtInWords: wa.length,
    cmsWords: wb.length,
    difference: same ? null : firstDifference(wa, wb),
    imagesBuiltIn: a.images.length,
    imagesCms: b.images.length,
  };
  results.push(result);
  console.log(`${result.textSame && result.menuSame && result.urlSame && result.headingSame ? "same " : "DIFF "} ${route} (${wa.length} words${same ? "" : `, CMS ${wb.length}`})`);
}
await browser.close();
stopServer();
fs.writeFileSync(OUT, JSON.stringify(results, null, 2));
const bad = results.filter((r) => !r.textSame || !r.menuSame || !r.urlSame || !r.headingSame);
if (cmsAnswers < cmsRoutes.length) {
  console.error(`Only ${cmsAnswers} of ${cmsRoutes.length} pages were answered by the CMS; the comparison is not valid.`);
  process.exit(2);
}
console.log(`\nThe CMS answered ${cmsAnswers} page requests (${builtInLayout.size} of the routes keep their built-in layout).`);
console.log(`${results.length - bad.length} of ${results.length} routes give the same text, menu and address with and without the CMS.`);
const crumbs = results.filter((r) => r.breadcrumbBuiltIn !== r.breadcrumbCms);
console.log(`${crumbs.length} routes have a different breadcrumb (informational): ${crumbs.map((r) => r.route).join(", ")}`);
for (const r of bad) console.log(` - ${r.route}: ${!r.headingSame ? "heading " : ""}${!r.textSame ? "text " : ""}${!r.menuSame ? "menu " : ""}${!r.urlSame ? "address " : ""}${r.difference ? `| built-in "${r.difference.builtIn}" | CMS "${r.difference.cms}"` : ""}`);
process.exit(bad.length ? 1 : 0);
