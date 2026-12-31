// Same-site policy check (spec ssasr-single-image-and-layout, Requirements 4.1 to 4.4 and 18.12).
// Loads every route of the website from the backend, which serves web/dist with its Content-Security-Policy, in
// real Chrome, and fails on any policy violation the browser reports.
//
// Usage (the backend must serve the build: SSASR_WEB_DIR=<path to web/dist>, see the README):
//   npm run build
//   node scripts/csp-check.mjs [--base http://localhost:8080] [--extra /test-page,/other]
// With SSASR_CSP_EMAIL and SSASR_CSP_PASSWORD set (an existing account), it also signs in and opens the admin
// screens and the page editor with TipTap. The values are never printed.
import fs from "node:fs";
import path from "node:path";
import { chromium } from "@playwright/test";

const argv = process.argv.slice(2);
const arg = (name, fallback) => {
  const i = argv.indexOf(`--${name}`);
  return i >= 0 ? argv[i + 1] : fallback;
};
const BASE = arg("base", "http://localhost:8080");
const EMAIL = process.env.SSASR_CSP_EMAIL;
const PASSWORD = process.env.SSASR_CSP_PASSWORD;

const inventory = JSON.parse(fs.readFileSync(path.resolve("scripts/layout-inventory.json"), "utf8"));
// --extra /a,/b adds pages, for example a test page with PDF, video and table sections (pdf.js runs a worker).
const EXTRA = (arg("extra", "") ?? "").split(",").map((r) => r.trim()).filter(Boolean);
const routes = [...Object.keys(inventory), ...EXTRA, "/no-such-page", "/admin/login"];

const browser = await chromium.launch({ channel: "chrome" });
const context = await browser.newContext({ viewport: { width: 1366, height: 900 }, reducedMotion: "reduce" });
// Collect violations in the page; console reports catch the ones raised before the listener exists.
await context.addInitScript(() => {
  window.__cspViolations = [];
  document.addEventListener("securitypolicyviolation", (e) => {
    window.__cspViolations.push(`${e.violatedDirective} blocked ${e.blockedURI || "inline"} (${e.sourceFile || "?"}:${e.lineNumber || 0})`);
  });
});
const page = await context.newPage();
const consoleReports = [];
page.on("console", (msg) => {
  const text = msg.text();
  if (/Content Security Policy|Refused to (load|apply|execute|connect|create)/i.test(text)) consoleReports.push(text);
});

const failures = [];
let checked = 0;

async function visit(route, { needsPolicy = true } = {}) {
  consoleReports.length = 0;
  let response;
  try {
    response = await page.goto(BASE + route, { waitUntil: "load", timeout: 30000 });
  } catch (e) {
    failures.push(`${route}: did not load (${e.name})`);
    return;
  }
  // Give lazy chunks and requests a moment; the admin area may keep a request open, so do not insist on silence.
  await page.waitForLoadState("networkidle", { timeout: 10000 }).catch(() => {});
  const policy = response?.headers()["content-security-policy"];
  if (needsPolicy && !policy) failures.push(`${route}: the document has no Content-Security-Policy (is the backend serving web/dist?)`);
  // Scroll through the page so lazy images and components load too.
  await page.evaluate(async () => {
    for (let y = 0; y < document.documentElement.scrollHeight; y += window.innerHeight) {
      window.scrollTo(0, y);
      await new Promise((r) => setTimeout(r, 50));
    }
    window.scrollTo(0, 0);
  });
  await page.waitForLoadState("networkidle", { timeout: 5000 }).catch(() => {});
  const violations = await page.evaluate(() => window.__cspViolations ?? []);
  for (const v of [...new Set([...violations, ...consoleReports])]) failures.push(`${route}: ${v}`);
  checked++;
}

for (const route of routes) await visit(route);

if (EMAIL && PASSWORD) {
  await page.goto(BASE + "/admin/login", { waitUntil: "load" });
  const emailField = page.locator('input[type="email"]');
  await emailField.waitFor({ timeout: 15000 });
  await emailField.fill(EMAIL);
  await page.locator('input[type="password"]').first().fill(PASSWORD);
  await page.getByRole("button", { name: "Sign in" }).click();
  await page.waitForURL((url) => !url.pathname.endsWith("/login"), { timeout: 15000 }).catch(() => {});
  if (page.url().includes("/login") || page.url().includes("change-password")) {
    failures.push("admin: could not sign in (wrong account, or the password must be changed first)");
  } else {
    for (const route of ["/admin", "/admin/media", "/admin/users", "/admin/site-chrome"]) await visit(route);
    // The page editor of the first page in the list, with TipTap and the drag-and-drop list.
    await page.goto(BASE + "/admin", { waitUntil: "load" });
    const edit = page.getByRole("link", { name: /^Edit / }).first();
    await edit.waitFor({ timeout: 15000 }).catch(() => {});
    const href = (await edit.count()) ? await edit.getAttribute("href") : null;
    if (href) await visit(href);
    else failures.push("admin: no page to open in the editor");
  }
} else {
  console.log("Admin screens skipped: set SSASR_CSP_EMAIL and SSASR_CSP_PASSWORD to include them.");
}

await browser.close();
console.log(`Checked ${checked} pages against ${BASE}.`);
if (failures.length) {
  console.error(`Policy check FAILED (${failures.length}):`);
  for (const f of failures) console.error("  " + f);
  process.exit(1);
}
console.log("No policy violations.");
