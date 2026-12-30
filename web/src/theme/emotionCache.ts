import createCache, { type EmotionCache } from "@emotion/cache";

/**
 * The nonce the backend put into this page (`<meta property="csp-nonce">`), or undefined in tests and in the Vite
 * dev server. The `nonce` property is read, not the attribute: browsers hide the attribute value from scripts.
 */
export function pageNonce(doc: Document = document): string | undefined {
  const meta = doc.querySelector<HTMLMetaElement>('meta[property="csp-nonce"]');
  const nonce = meta?.nonce || meta?.getAttribute("nonce") || "";
  // An unreplaced placeholder (a build served without the backend) is no nonce.
  return nonce && nonce !== "__CSP_NONCE__" ? nonce : undefined;
}

/**
 * The Emotion cache for MUI. Its <style> elements carry the page nonce, so the Content-Security-Policy can allow
 * them without 'unsafe-inline' (spec ssasr-single-image-and-layout, Requirement 4.3).
 */
export function createEmotionCache(nonce: string | undefined = pageNonce()): EmotionCache {
  return createCache({ key: "css", nonce, prepend: true });
}
