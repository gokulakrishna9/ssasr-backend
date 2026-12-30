package com.ssasr.cms.site;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * {@code index.html} of the website build, read once at start-up. Vite writes {@link #PLACEHOLDER} into the nonce
 * attribute of the tags it emits ({@code html.cspNonce} in {@code web/vite.config.ts}); every response gets a new
 * nonce in its place (Requirement 4.3), so the page can never be answered with 304 (Requirement 3.4).
 */
public final class IndexHtml {

  /** The placeholder Vite writes; {@code web/vite.config.ts} must use the same text. */
  public static final String PLACEHOLDER = "__CSP_NONCE__";

  /** Exchange attribute that holds the nonce of an {@code index.html} response, for the policy header. */
  public static final String NONCE_ATTRIBUTE = IndexHtml.class.getName() + ".nonce";

  private static final SecureRandom RANDOM = new SecureRandom();

  private final String template;

  private IndexHtml(String template) {
    this.template = template;
  }

  /** The page, or {@code null} when it has no placeholder (a build without {@code html.cspNonce}). */
  static IndexHtml of(String html) {
    return html.contains(PLACEHOLDER) ? new IndexHtml(html) : null;
  }

  public String render(String nonce) {
    return template.replace(PLACEHOLDER, nonce);
  }

  /** 16 random bytes, Base64 (24 characters): a valid CSP nonce source. */
  public static String newNonce() {
    byte[] bytes = new byte[16];
    RANDOM.nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }
}
