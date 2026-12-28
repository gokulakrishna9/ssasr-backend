package com.ssasr.cms.page;

import com.ssasr.cms.richtext.ClaimWarning;
import java.util.List;

/** A page with all its tabs and sections, hidden ones included, and the claim terms visitors would see. */
public record PageDetailView(PageView page, List<TabDetailView> tabs, List<ClaimWarning> warnings) {}