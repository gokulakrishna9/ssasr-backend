// Seed generator (design "Seed Generation"). Renders every route of the website (web/) in Chrome, cuts the page into
// Sections, and writes pages.json, media.json, the image files and seed-report.md.
//
//   npm run generate                 all routes, writes src/main/resources/seed and tools/seed-generator/seed-report.md
//   npm run generate -- --pilot      the five pilot pages only, writes to tools/seed-generator/pilot/ (task 1.4)
//   npm run generate -- --only /about,/contact --out some/dir
//   --no-build                       reuse the build in %TEMP%/ssasr-seed-dist
//
// The website (web/) is read, never changed: the app is built into a temporary folder and the folder is served by `vite preview`.
import { spawn, spawnSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { chromium } from "playwright";
import { collectImageData, mediaFor } from "./lib/media.mjs";
import { renderReport } from "./lib/report.mjs";
import { buildSections } from "./lib/sections.mjs";
import { buildPageTree, checkTree, countByKind } from "./lib/site.mjs";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const UNIFIED = path.resolve(HERE, "../../web"); // the website, copied from ssasr-unified 36aaa3b
const BACKEND = path.resolve(HERE, "../..");
const DIST = path.join(os.tmpdir(), "ssasr-seed-dist");
const PORT = 4180;
const BASE = `http://localhost:${PORT}`;
const PILOT = ["/about", "/biophoton/about/history", "/biophoton/research/research-areas", "/biophoton/fund-research/equipment", "/contact"];

const argv = process.argv.slice(2);
const flag = (name) => argv.includes(`--${name}`);
const option = (name) => (argv.includes(`--${name}`) ? argv[argv.indexOf(`--${name}`) + 1] : null);
const pilot = flag("pilot");
const only = pilot ? PILOT : option("only")?.split(",") ?? null;
const outDir = path.resolve(option("out") ?? (pilot ? path.join(HERE, "pilot") : path.join(BACKEND, "src/main/resources/seed")));
const reportFile = pilot ? path.join(outDir, "seed-report.md") : path.join(HERE, "seed-report.md");

const load = (file) => import(pathToFileURL(path.join(UNIFIED, file)).href);

// ---- the site as data ----
const navigationData = (await load("src/data/navigation.ts")).navigationData;
const biophotonSections = (await load("src/data/biophoton/navigation.ts")).default;
const pageMetaModule = await load("src/data/pageMeta.ts");
const routes = Object.keys(JSON.parse(fs.readFileSync(path.join(UNIFIED, "scripts/layout-inventory.json"), "utf8")));
const dataModules = [];
for (const dir of ["src/data", "src/data/biophoton"]) {
  for (const name of fs.readdirSync(path.join(UNIFIED, dir))) {
    if (name.endsWith(".ts") && !name.endsWith(".test.ts")) dataModules.push(Object.values(await load(`${dir}/${name}`)));
  }
}
const imageData = collectImageData(dataModules);

const pages = buildPageTree({ navigationData, biophotonSections, routes });
const problems = checkTree(pages, routes);
if (problems.length) {
  console.error("The page tree does not match the routes:\n  " + problems.join("\n  "));
  process.exit(1);
}
const counts = countByKind(pages);
console.log(`Page tree: ${counts.CONTENT} CONTENT, ${counts.GROUP} GROUP, ${counts.LINK} LINK`);

// ---- build and serve the website (read only) ----
function run(command, args, options) {
  const result = spawnSync(command, args, { stdio: "inherit", ...options });
  if (result.status !== 0) throw new Error(`${command} ${args.join(" ")} failed`);
}
if (!flag("no-build")) {
  console.log("Building the website (web/) into " + DIST);
  fs.rmSync(DIST, { recursive: true, force: true });
  // The seed is today's built-in text: the app is built with its CMS client switched off, so no page asks the backend.
  run(process.execPath, [path.join(UNIFIED, "node_modules/vite/bin/vite.js"), "build", "--outDir", DIST, "--emptyOutDir", "--logLevel", "warn"], {
    cwd: UNIFIED,
    env: { ...process.env, VITE_CMS_ENABLED: "false" },
  });
}
const server = spawn(process.execPath, [path.join(UNIFIED, "node_modules/vite/bin/vite.js"), "preview", "--outDir", DIST, "--port", String(PORT), "--strictPort"], { cwd: UNIFIED, stdio: "ignore" });
const stopServer = () => {
  if (server.pid) spawnSync("taskkill", ["/pid", String(server.pid), "/T", "/F"], { stdio: "ignore" });
};
process.on("exit", stopServer);
for (let i = 0; ; i++) {
  try {
    if ((await fetch(BASE + "/")).ok) break;
  } catch {
    /* not up yet */
  }
  if (i > 120) throw new Error("vite preview did not start");
  await new Promise((r) => setTimeout(r, 250));
}

// ---- render and read ----
const config = JSON.parse(fs.readFileSync(path.join(HERE, "code-driven.json"), "utf8"));
const browser = await chromium.launch({ channel: "chrome" });
const context = await browser.newContext({ viewport: { width: 1920, height: 1080 }, reducedMotion: "reduce" });
await context.addInitScript({ path: path.join(HERE, "browser/extract.js") });
// and in case a build with the CMS switched on is reused (--no-build): no request reaches a running backend
await context.route("**/api/**", (route) => route.abort());
const tab = await context.newPage();

async function read(route) {
  await tab.goto(BASE + route, { waitUntil: "networkidle" });
  await tab.evaluate(async () => {
    await document.fonts.ready;
    document.querySelectorAll("img[loading=lazy]").forEach((img) => img.removeAttribute("loading"));
    await Promise.all([...document.images].map((img) => (img.complete ? null : new Promise((r) => { img.onload = img.onerror = r; }))));
  });
  return tab.evaluate((cfg) => window.__seedExtract(cfg), { skipSelector: config.skip, groupSelector: config.group, subtitle: config.subtitle, codeDriven: config.codeDriven });
}

const media = new Map(); // fileName -> record
const results = [];
const metaOf = (p) => pageMetaModule.pageMeta[p];
for (const page of pages) {
  const selected = !only || only.includes(page.path);
  if (page.kind !== "CONTENT") {
    if (selected || !only) results.push({ page: { ...page, title: page.menuLabel, metaDescription: null, tabs: [] }, report: { sections: 0 } });
    continue;
  }
  if (!selected) continue;
  const extracted = await read(page.path);
  const built = buildSections(extracted.atoms);
  const missingImages = [];
  for (const section of built.sections) section.body = mapImages(section.body, extracted, missingImages);
  const title = extracted.title ?? page.menuLabel ?? page.path;
  const meta = metaOf(page.path);
  results.push({
    page: {
      ...page,
      menuLabel: page.menuLabel ?? title,
      title,
      metaDescription: meta?.description ?? null,
      tabs: [
        {
          slug: "main",
          title: "Main",
          hasCodeContent: built.hasCodeContent,
          sections: built.sections.map((s) => ({ placement: s.placement, sortOrder: s.sortOrder, heading: s.heading, visible: true, body: s.body })),
        },
      ],
    },
    report: { sections: built.sections, code: built.code, interleaved: built.interleaved, uncovered: extracted.uncovered, notes: [...built.notes, ...extracted.notes], missingImages, hasMeta: Boolean(meta), title: extracted.title },
  });
  process.stdout.write(`${page.path}: ${built.sections.length} sections, ${built.code.length} code parts\n`);
}
await browser.close();
stopServer();

/** Replaces the image address in each image node by the file name of its Media record; drops images that have no file. */
function mapImages(node, extracted, missing) {
  if (node.type === "image") {
    const src = node.attrs.mediaRef;
    const alt = extracted.images.find((i) => i.src === src)?.alt ?? "";
    let record = mediaFor(UNIFIED, src, alt, imageData);
    if (!record || !record.contentType) {
      missing.push(src);
      return null;
    }
    if (!media.has(record.fileName)) media.set(record.fileName, { ...record, usedBy: new Set() });
    media.get(record.fileName).usedBy.add(src);
    return { type: "image", attrs: { mediaRef: record.fileName } };
  }
  if (!node.content) return node;
  const content = node.content.map((c) => mapImages(c, extracted, missing)).filter(Boolean);
  if (node.type === "paragraph" && node.content.length && !content.length) return null;
  const copy = { ...node };
  if (content.length) copy.content = content;
  else delete copy.content;
  if (node.type === "doc" && !content.length) copy.content = [{ type: "paragraph" }];
  return copy;
}

// ---- write ----
fs.mkdirSync(path.join(outDir, "media"), { recursive: true });
for (const file of fs.readdirSync(path.join(outDir, "media"))) fs.rmSync(path.join(outDir, "media", file));
const mediaList = [...media.values()].sort((a, b) => a.fileName.localeCompare(b.fileName));
for (const m of mediaList) fs.copyFileSync(m.sourcePath, path.join(outDir, "media", m.fileName));
const publicMedia = mediaList.map(({ sourcePath, usedBy, hasDataEntry, ...rest }) => rest);
const write = (name, value) => fs.writeFileSync(path.join(outDir, name), JSON.stringify(value, null, 2) + "\n", "utf8");
write("pages.json", results.map((r) => r.page));
write("media.json", publicMedia);
write("routes.json", routes); // every route of the app: the seed tests check that each one has a CONTENT page
fs.writeFileSync(reportFile, renderReport({ results, media: mediaList, counts, routes: routes.length, unified: path.relative(BACKEND, UNIFIED) }), "utf8");
console.log(`Wrote ${results.length} pages, ${mediaList.length} images to ${outDir}\nReport: ${reportFile}`);
