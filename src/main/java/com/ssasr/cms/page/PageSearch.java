package com.ssasr.cms.page;

/**
 * Filters and sort for the admin page list. Every field may be null (no filter). {@code q} is a
 * contains-match on the title.
 */
public record PageSearch(Site site, PageState state, PageKind kind, String q, Sort sort, boolean descending) {

  /** The only fields the list may be sorted by (Requirement: a fixed list of sort fields per endpoint). */
  public enum Sort {
    PATH("path"),
    TITLE("title"),
    UPDATED_AT("updatedAt");

    private final String property;

    Sort(String property) {
      this.property = property;
    }

    public String property() {
      return property;
    }
  }

  public static PageSearch all() {
    return new PageSearch(null, null, null, null, Sort.UPDATED_AT, true);
  }
}
