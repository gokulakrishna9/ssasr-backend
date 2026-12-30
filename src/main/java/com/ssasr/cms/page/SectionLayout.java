package com.ssasr.cms.page;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * How a section sits on the 12-column grid of its tab (Requirement 8): its width at each breakpoint, whether it starts a
 * new row, and its card style. Only numbers from 1 to 12 and names from the list: no free text, CSS or colours (8.7).
 * In a request every field is required, so a layout is always replaced as a whole.
 */
public record SectionLayout(
    @NotNull @Min(1) @Max(12) Integer xs,
    @NotNull @Min(1) @Max(12) Integer sm,
    @NotNull @Min(1) @Max(12) Integer md,
    @NotNull @Min(1) @Max(12) Integer lg,
    @NotNull Boolean newRow,
    @NotNull CardStyle cardStyle) {

  /** Today's look (D17): full width everywhere, its own row, no card. */
  public static final SectionLayout DEFAULT = new SectionLayout(12, 12, 12, 12, true, CardStyle.PLAIN);

  public boolean isDefault() {
    return equals(DEFAULT);
  }

  public static SectionLayout of(PageSection s) {
    return new SectionLayout(s.getWXs(), s.getWSm(), s.getWMd(), s.getWLg(), s.isNewRow(), s.getCardStyle());
  }

  public void applyTo(PageSection s) {
    s.setWXs(xs);
    s.setWSm(sm);
    s.setWMd(md);
    s.setWLg(lg);
    s.setNewRow(newRow);
    s.setCardStyle(cardStyle);
  }
}
