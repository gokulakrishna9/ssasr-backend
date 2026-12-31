package com.ssasr.cms.component;

import com.ssasr.cms.media.MediaKind;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Validates a component for a write (layout spec, Requirement 11.3 to 11.5). A configuration over 256 KB is refused
 * before it is walked; the media it names are looked up in one query; any problem ends as HTTP 400 with the field
 * {@code component.config.<path>} (or {@code component.type}).
 */
@Service
public class ComponentService {
  public static final int MAX_BYTES = 256 * 1024;
  public static final String TYPE_FIELD = "component.type";
  public static final String CONFIG_FIELD = "component.config";

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private final ComponentRegistry registry;
  private final MediaRepository media;

  public ComponentService(ComponentRegistry registry, MediaRepository media) {
    this.registry = registry;
    this.media = media;
  }

  public Mono<ComponentValidator.Valid> validate(String typeName, JsonNode config) {
    return Mono.defer(() -> {
      ComponentType type = registry.find(typeName).orElseThrow(() -> InvalidRequestException.of(TYPE_FIELD,
          "must be one of " + String.join(", ", registry.names())));
      if (config == null || config.isNull()) {
        throw InvalidRequestException.of(CONFIG_FIELD, "is required");
      }
      if (MAPPER.writeValueAsBytes(config).length > MAX_BYTES) {
        throw InvalidRequestException.of(CONFIG_FIELD, "must be at most 256 KB");
      }
      Set<Long> referenced = ComponentValidator.referencedMediaIds(type, config);
      Mono<Map<Long, MediaKind>> existing = referenced.isEmpty()
          ? Mono.just(Map.of())
          : media.findByIdIn(referenced).collectMap(Media::getId, Media::getKind);
      return existing.map(kinds -> switch (ComponentValidator.validate(type, config, kinds)) {
        case ComponentValidator.Valid valid -> valid;
        case ComponentValidator.Invalid invalid -> throw InvalidRequestException.of(field(invalid.path()), invalid.message());
      });
    });
  }

  /** The texts a Visitor reads in a stored component, for the claim check; none for a type the backend no longer knows. */
  public List<String> visibleTexts(String typeName, JsonNode config) {
    return registry.find(typeName).map(type -> ComponentValidator.visibleTexts(type, config)).orElse(List.of());
  }

  static String field(String path) {
    if (path.isEmpty()) {
      return CONFIG_FIELD;
    }
    return CONFIG_FIELD + (path.startsWith("[") ? "" : ".") + path;
  }
}
