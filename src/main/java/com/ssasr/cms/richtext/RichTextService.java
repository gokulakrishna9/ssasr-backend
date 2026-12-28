package com.ssasr.cms.richtext;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import java.util.Set;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * Validates a section body for a write (Requirement 7). It asks the database in one query which of the images
 * the body mentions exist, then runs the pure {@link RichTextValidator}. An invalid body ends as HTTP 400 with the
 * failing path as the field.
 */
@Service
public class RichTextService {

  private final MediaRepository media;

  public RichTextService(MediaRepository media) {
    this.media = media;
  }

  /** Emits the validated body and the images it uses, or fails with an {@code InvalidRequestException}. */
  public Mono<RichTextValidator.Valid> validate(JsonNode body) {
    Set<Long> referenced = RichTextValidator.referencedMediaIds(body);
    Mono<Set<Long>> existing = referenced.isEmpty()
        ? Mono.just(Set.<Long>of())
        : media.findByIdIn(referenced).map(Media::getId).collect(java.util.stream.Collectors.toUnmodifiableSet());
    return existing.map(ids -> RichTextValidator.requireValid(body, ids));
  }
}
