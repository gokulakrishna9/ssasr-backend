package com.ssasr.cms.common.web;

/** Masks an email address for logs: {@code alice@example.org} becomes {@code a***@example.org}. */
public final class EmailMasker {

  private EmailMasker() {}

  public static String mask(String email) {
    if (email == null || email.isBlank()) {
      return "";
    }
    int at = email.indexOf('@');
    if (at <= 0) {
      return "***";
    }
    return email.charAt(0) + "***" + email.substring(at);
  }
}
