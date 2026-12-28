package com.ssasr.cms.page;

import com.ssasr.cms.richtext.ClaimWarning;
import java.util.List;

/** The saved page and the Claim_List terms found in its visitor text (Requirement 6.8). Warnings never block a save. */
public record PageChangeResponse(PageView page, List<ClaimWarning> warnings) {}