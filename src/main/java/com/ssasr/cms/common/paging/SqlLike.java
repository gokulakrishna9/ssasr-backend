package com.ssasr.cms.common.paging;

/** Builds a {@code LIKE} pattern from text a user typed, so that {@code %}, {@code _} and {@code \} match themselves. */
public final class SqlLike {

  private SqlLike() {}

  /** {@code "50%_off"} becomes {@code "%50\%\_off%"}: contains-match with MySQL's default escape character. */
  public static String contains(String text) {
    String escaped = text.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    return "%" + escaped + "%";
  }
}
