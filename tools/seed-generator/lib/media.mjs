// Images: which files a seeded Section uses, and the Media records for them (design "Seed Generation", step 7).
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";

const PUBLIC_PREFIX = "/ssasr-images/";
const ASSET_PREFIX = "/assets/images/";
const TYPES = { ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".png": "image/png", ".gif": "image/gif", ".webp": "image/webp" };

/** Where the file of a served image address lives in ssasr-unified, or null when it is not one of the two image folders. */
export function sourceFile(unifiedRoot, src) {
  let rel;
  let base;
  if (src.startsWith(PUBLIC_PREFIX)) {
    base = path.join(unifiedRoot, "public", "ssasr-images");
    rel = src.slice(PUBLIC_PREFIX.length);
  } else if (src.startsWith(ASSET_PREFIX)) {
    base = path.join(unifiedRoot, "assets", "images");
    rel = src.slice(ASSET_PREFIX.length);
  } else {
    return null;
  }
  const file = path.resolve(base, rel);
  if (!file.startsWith(base + path.sep)) return null;
  return fs.existsSync(file) && fs.statSync(file).isFile() ? file : null;
}

/**
 * Collects every object that looks like an image reference (a `src` that is an absolute path, and an `alt`) from the
 * exported data of ssasr-unified, with the fields the Media record needs. Keyed by `src`.
 */
export function collectImageData(modules) {
  const found = new Map();
  const seen = new Set();
  const walk = (value) => {
    if (!value || typeof value !== "object" || seen.has(value)) return;
    seen.add(value);
    if (typeof value.src === "string" && value.src.startsWith("/") && typeof value.alt === "string") {
      const entry = {
        alt: value.alt,
        caption: typeof value.caption === "string" ? value.caption : null,
        credit: typeof value.credit === "string" ? value.credit : null,
        copyrightCleared: value.copyrightCleared === true,
        copyrightNote: typeof value.copyrightNote === "string" ? value.copyrightNote : null,
        flagged: "copyrightCleared" in value,
      };
      const old = found.get(value.src);
      // when a file is described twice, the cleared description wins only if it is the only one that says so
      if (!old || (!old.flagged && entry.flagged)) found.set(value.src, entry);
    }
    for (const child of Array.isArray(value) ? value : Object.values(value)) walk(child);
  };
  modules.forEach(walk);
  return found;
}

/**
 * The Media record for an image address, named by the content of the file (first 32 hex characters of its SHA-256),
 * so the same picture is one record however many pages use it and a second run finds it again.
 */
export function mediaFor(unifiedRoot, src, renderedAlt, imageData) {
  const file = sourceFile(unifiedRoot, src);
  if (!file) return null;
  const ext = path.extname(file).toLowerCase();
  const contentType = TYPES[ext];
  const bytes = fs.readFileSync(file);
  const hash = crypto.createHash("sha256").update(bytes).digest("hex").slice(0, 32);
  const data = imageData.get(src) ?? null;
  return {
    fileName: hash + (ext === ".jpeg" ? ".jpg" : ext),
    originalName: path.basename(file),
    contentType: contentType ?? null,
    sizeBytes: bytes.length,
    altText: renderedAlt || data?.alt || null,
    caption: data?.caption ?? null,
    credit: data?.credit ?? null,
    copyrightCleared: data?.copyrightCleared === true,
    copyrightNote: data?.copyrightNote ?? null,
    hasDataEntry: data !== null,
    sourcePath: file,
  };
}