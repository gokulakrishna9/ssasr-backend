/// <reference types="vitest" />
import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";
import fs from "node:fs";
import path from "node:path";
import type { Plugin } from "vite";

// Serves ./assets/images at /assets/images/<file> in dev/preview and copies it into dist/ on build.
function siteImages(): Plugin {
  const dir = path.resolve(process.cwd(), "assets/images");
  const prefix = "/assets/images/";
  const serve = (req: { url?: string }, res: any, next: () => void) => {
    const url = (req.url ?? "").split("?")[0];
    if (!url.startsWith(prefix)) return next();
    const file = path.join(dir, path.normalize(decodeURIComponent(url.slice(prefix.length))));
    if (!file.startsWith(dir + path.sep) || !fs.existsSync(file) || !fs.statSync(file).isFile()) return next();
    const types: Record<string, string> = { ".png": "image/png", ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".gif": "image/gif", ".webp": "image/webp", ".svg": "image/svg+xml" };
    res.setHeader("Content-Type", types[path.extname(file).toLowerCase()] ?? "application/octet-stream");
    res.end(fs.readFileSync(file));
  };
  return {
    name: "ssasr-site-images",
    configureServer(server) {
      server.middlewares.use(serve);
    },
    configurePreviewServer(server) {
      server.middlewares.use(serve);
    },
    generateBundle() {
      if (!fs.existsSync(dir)) return;
      for (const name of fs.readdirSync(dir)) {
        if (name.startsWith(".") || name.endsWith(".md")) continue;
        this.emitFile({ type: "asset", fileName: `assets/images/${name}`, source: fs.readFileSync(path.join(dir, name)) });
      }
    },
  };
}

// The deployment base path comes from a single value: VITE_BASE_PATH (default "/").
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), "");
  return {
    base: env.VITE_BASE_PATH || "/",
    plugins: [react(), siteImages()],
    // Vite writes this placeholder into the nonce attribute of every script, style and link tag it emits, and into
    // <meta property="csp-nonce">. The backend replaces it with a new nonce per response (IndexHtml.PLACEHOLDER).
    html: { cspNonce: "__CSP_NONCE__" },
    // Fonts stay files: inlined as data: URIs (Vite does this under 4 KB) the policy's font-src 'self' blocks them.
    build: { assetsInlineLimit: (file: string) => (/\.(woff2?|ttf|otf|eot)$/i.test(file) ? false : undefined) },
    // The CMS API of the backend (task 11.1). In production the backend serves the website and the API on one origin.
    server: { proxy: { "/api": "http://localhost:8080" } },
    test: {
      // The pages show their built-in content in tests; a test that needs CMS output switches it on with vi.stubEnv.
      env: { VITE_CMS_ENABLED: "false" },
      environment: "jsdom",
      globals: true,
      setupFiles: ["./src/setupTests.ts"],
      // Tests run in Node, which would pick mammoth's Node build (it wants a file path or Buffer). The website build
      // uses the browser build through the package's "browser" field; the tests use the same one.
      alias: [{ find: /^mammoth$/, replacement: "mammoth/mammoth.browser.js" }],
    },
  };
});

