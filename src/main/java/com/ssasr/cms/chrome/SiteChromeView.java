package com.ssasr.cms.chrome;

import com.ssasr.cms.richtext.ClaimWarning;
import java.time.LocalDateTime;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * The draft of the header and footer for the admin screen. {@code changed} is true when it differs from the published
 * copy; {@code publishedAt} is null until the first publish. A claim warning's {@code field} is the path of the text,
 * for example {@code footer.extras[2].text}. {@code publishedItemIds} name the published Extra_Items as
 * {@code header/<id>} or {@code footer/<id>}: only an ADMIN may delete those.
 */
public record SiteChromeView(long version, JsonNode content, boolean changed, LocalDateTime updatedAt,
    LocalDateTime publishedAt, List<String> publishedItemIds, List<ClaimWarning> warnings) {}
