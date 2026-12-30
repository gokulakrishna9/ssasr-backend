import { afterEach, describe, expect, it } from "vitest";
import { createEmotionCache, pageNonce } from "./emotionCache";

function addMeta(nonce: string) {
  const meta = document.createElement("meta");
  meta.setAttribute("property", "csp-nonce");
  meta.setAttribute("nonce", nonce);
  document.head.appendChild(meta);
}

describe("emotion cache nonce", () => {
  afterEach(() => document.head.querySelectorAll('meta[property="csp-nonce"]').forEach((m) => m.remove()));

  it("reads the nonce the backend put into the page", () => {
    addMeta("q83ZLxdS0rZr8bHnbFq1Vg==");
    expect(pageNonce()).toBe("q83ZLxdS0rZr8bHnbFq1Vg==");
    expect(createEmotionCache().nonce).toBe("q83ZLxdS0rZr8bHnbFq1Vg==");
  });

  it("has no nonce without the meta tag or with the unreplaced placeholder", () => {
    expect(pageNonce()).toBeUndefined();
    addMeta("__CSP_NONCE__");
    expect(pageNonce()).toBeUndefined();
    expect(createEmotionCache().nonce).toBeUndefined();
  });
});
