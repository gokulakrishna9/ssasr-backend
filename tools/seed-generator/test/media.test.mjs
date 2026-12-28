import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { collectImageData, mediaFor, sourceFile } from "../lib/media.mjs";

const root = fs.mkdtempSync(path.join(os.tmpdir(), "seed-media-"));
fs.mkdirSync(path.join(root, "public/ssasr-images/sub"), { recursive: true });
fs.mkdirSync(path.join(root, "assets/images"), { recursive: true });
fs.writeFileSync(path.join(root, "public/ssasr-images/sub/a b.jpeg"), "same bytes");
fs.writeFileSync(path.join(root, "assets/images/copy.png"), "same bytes");
fs.writeFileSync(path.join(root, "assets/images/other.png"), "other bytes");

test("an address maps to a file inside the two image folders only", () => {
  assert.ok(sourceFile(root, "/ssasr-images/sub/a b.jpeg"));
  assert.ok(sourceFile(root, "/assets/images/copy.png"));
  assert.equal(sourceFile(root, "/ssasr-images/../../etc/passwd"), null);
  assert.equal(sourceFile(root, "/assets/images/missing.png"), null);
  assert.equal(sourceFile(root, "/somewhere/else.png"), null);
});

test("image data is collected from nested exported values", () => {
  const found = collectImageData([[{ list: [{ src: "/ssasr-images/x.jpg", alt: "An x", caption: "C", credit: "Me", copyrightCleared: true }] }, { src: "/assets/images/y.png", alt: "A y" }, { src: "https://example.org/z.png", alt: "no" }]]);
  assert.equal(found.size, 2);
  assert.deepEqual(found.get("/ssasr-images/x.jpg"), { alt: "An x", caption: "C", credit: "Me", copyrightCleared: true, copyrightNote: null, flagged: true });
  assert.equal(found.get("/assets/images/y.png").copyrightCleared, false);
  assert.equal(found.get("/assets/images/y.png").flagged, false);
});

test("the Media record is named by the content of the file", () => {
  const data = collectImageData([[{ src: "/ssasr-images/sub/a b.jpeg", alt: "Data alt", copyrightCleared: true, credit: "Photographer" }]]);
  const a = mediaFor(root, "/ssasr-images/sub/a b.jpeg", "Rendered alt", data);
  const b = mediaFor(root, "/assets/images/copy.png", "", new Map());
  const c = mediaFor(root, "/assets/images/other.png", "", new Map());
  assert.match(a.fileName, /^[0-9a-f]{32}\.jpg$/);
  assert.equal(a.fileName.slice(0, 32), b.fileName.slice(0, 32)); // same bytes, same name stem
  assert.notEqual(a.fileName.slice(0, 32), c.fileName.slice(0, 32));
  assert.equal(a.originalName, "a b.jpeg");
  assert.equal(a.contentType, "image/jpeg");
  assert.equal(a.altText, "Rendered alt");
  assert.equal(a.credit, "Photographer");
  assert.equal(a.copyrightCleared, true);
  assert.equal(c.copyrightCleared, false); // no data entry: not cleared
  assert.equal(c.hasDataEntry, false);
  assert.equal(mediaFor(root, "/nowhere.png", "", new Map()), null);
});