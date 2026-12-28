package com.ssasr.cms.page;

import com.ssasr.cms.richtext.ClaimWarning;
import java.util.List;

public record SectionChangeResponse(SectionView section, List<ClaimWarning> warnings) {}