package com.ssasr.cms.component;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.richtext.PublicBodyAssembler;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Turns stored component configurations into what a Visitor may see (layout spec, Requirement 11.6). Each media
 * field becomes {@code {id, kind, src, alt, credit, width, height}} when its media is copyright-cleared. A missing or
 * uncleared one is handled as its field says: {@code DROP_ITEM} leaves out the list item that holds it, {@code NULL}
 * keeps the field as null. All media of all components of a page are loaded in one query. The stored tree is never
 * modified.
 */
@Component
public class PublicComponentAssembler {
  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  /** Marks a value whose list item is left out. */
  private static final JsonNode DROP = MAPPER.createObjectNode().put("__drop", true);

  /** A stored component: its type name and configuration. */
  public record Stored(String type, JsonNode config) {}

  private final ComponentRegistry registry;
  private final MediaRepository media;

  public PublicComponentAssembler(ComponentRegistry registry, MediaRepository media) {
    this.registry = registry;
    this.media = media;
  }

  /**
   * The public configurations, in the same order. An entry is null when the component is left out: its type is no
   * longer known, or nothing of it may be shown.
   */
  public Mono<List<JsonNode>> assembleAll(List<Stored> components) {
    Set<Long> ids = new HashSet<>();
    for (Stored c : components) {
      registry.find(c.type()).ifPresent(type -> ids.addAll(ComponentValidator.referencedMediaIds(type, c.config())));
    }
    Mono<Map<Long, Media>> cleared = ids.isEmpty()
        ? Mono.just(Map.<Long, Media>of())
        : media.findByIdIn(ids).filter(Media::isCopyrightCleared).collect(Collectors.toMap(Media::getId, Function.identity()));
    return cleared.map(map -> {
      List<JsonNode> out = new ArrayList<>(components.size());
      for (Stored c : components) {
        out.add(registry.find(c.type()).map(type -> transform(type, c.config(), map)).orElse(null));
      }
      return out;
    });
  }

  /** The pure part: {@code cleared} holds only the media that may be shown. Null when the component is left out. */
  public static JsonNode transform(ComponentType type, JsonNode config, Map<Long, Media> cleared) {
    JsonNode result = copy(type.schema(), config, cleared);
    return result == DROP ? null : result;
  }

  private static JsonNode copy(ConfigSchema.Spec spec, JsonNode node, Map<Long, Media> cleared) {
    if (node == null) {
      return null;
    }
    return switch (spec) {
      case ConfigSchema.MediaRef m -> publicMedia(m, node, cleared);
      case ConfigSchema.ObjectSpec o -> {
        if (!node.isObject()) {
          yield node.deepCopy();
        }
        ObjectNode out = MAPPER.createObjectNode();
        for (ConfigSchema.Field f : o.fields().values()) {
          JsonNode child = node.get(f.name());
          if (child == null) {
            continue;
          }
          JsonNode copied = copy(f.spec(), child, cleared);
          if (copied == DROP) {
            yield DROP; // the nearest list leaves this item out
          }
          out.set(f.name(), copied);
        }
        yield out;
      }
      case ConfigSchema.ListSpec l -> {
        if (!node.isArray()) {
          yield node.deepCopy();
        }
        ArrayNode out = MAPPER.createArrayNode();
        for (JsonNode item : node) {
          JsonNode copied = copy(l.item(), item, cleared);
          if (copied != DROP) {
            out.add(copied);
          }
        }
        // Fewer items than the list needs (a carousel without slides): what holds the list cannot be shown either.
        yield out.size() < l.min() ? DROP : out;
      }
      default -> node.deepCopy();
    };
  }

  private static JsonNode publicMedia(ConfigSchema.MediaRef spec, JsonNode node, Map<Long, Media> cleared) {
    Media m = node.isIntegralNumber() && node.canConvertToLong() ? cleared.get(node.longValue()) : null;
    if (m == null) {
      return spec.onMissing() == ConfigSchema.OnMissing.DROP_ITEM ? DROP : MAPPER.nullNode();
    }
    ObjectNode out = MAPPER.createObjectNode();
    out.put("id", m.getId());
    out.put("kind", MediaKind.ofContentType(m.getContentType()).name());
    out.put("src", PublicBodyAssembler.MEDIA_URL + m.getId());
    putIfSet(out, "alt", m.getAltText());
    putIfSet(out, "credit", m.getCredit());
    if (m.getWidth() != null) {
      out.put("width", m.getWidth());
    }
    if (m.getHeight() != null) {
      out.put("height", m.getHeight());
    }
    return out;
  }

  private static void putIfSet(ObjectNode node, String name, String value) {
    if (value != null && !value.isBlank()) {
      node.put(name, value);
    }
  }
}
