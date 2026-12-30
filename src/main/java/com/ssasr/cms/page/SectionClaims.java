package com.ssasr.cms.page;

import com.ssasr.cms.component.ComponentService;
import com.ssasr.cms.richtext.ClaimScanner;
import com.ssasr.cms.richtext.ClaimWarning;
import java.util.List;
import org.springframework.stereotype.Component;

/** The Claim_List warnings of a stored section, text or component (Requirement 6.6; layout spec, Requirement 11.7). */
@Component
class SectionClaims {
  private final ClaimScanner claims;
  private final ComponentService components;

  SectionClaims(ClaimScanner claims, ComponentService components) {
    this.claims = claims;
    this.components = components;
  }

  List<ClaimWarning> scan(PageSection s) {
    if (s.getKind() == SectionKind.COMPONENT) {
      return claims.scanTexts(s.getId(), s.getHeading(),
          components.visibleTexts(s.getComponentType(), SectionView.parseBody(s.getComponentConfig())));
    }
    return claims.scanSection(s.getId(), s.getHeading(), SectionView.parseBody(s.getBody()));
  }
}
