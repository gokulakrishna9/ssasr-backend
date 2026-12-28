package com.ssasr.cms.richtext;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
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
 * Turns stored section bodies into what a Visitor may see (Requirements 5.6 and 8.4). An image whose media is
 * cleared becomes {@code {type: image, attrs: {src: "/api/v1/media/{id}", alt, caption, credit, width, height}}}.
 * An image that is not cleared, or whose media no longer exists, is removed. Everything else is copied unchanged.
 * The stored tree is never modified.
 */
@Component
public class PublicBodyAssembler {

  public static final String MEDIA_URL = "/api/v1/media/";

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final int MAX_DEPTH = 64;

  private final MediaRepository media;

  public PublicBodyAssembler(MediaRepository media) {
    this.media = media;
  }

  public Mono<JsonNode> assemble(JsonNode body) {
    return assembleAll(List.of(body)).map(list -> list.get(0));
  }

  /** Assembles several bodies (all sections of a page) with one database query for all their images. */
  public Mono<List<JsonNode>> assembleAll(List<JsonNode> bodies) {
    Set<Long> ids = new HashSet<>();
    bodies.forEach(body -> ids.addAll(RichTextValidator.referencedMediaIds(body)));
    Mono<Map<Long, Media>> cleared = ids.isEmpty()
        ? Mono.just(Map.<Long, Media>of())
        : media.findByIdIn(ids).filter(Media::isCopyrightCleared).collect(Collectors.toMap(Media::getId, Function.identity()));
    return cleared.map(map -> bodies.stream().map(body -> transform(body, map)).toList());
  }

  /** The pure part: {@code cleared} holds only the media that may be shown. */
  public static JsonNode transform(JsonNode body, Map<Long, Media> cleared) {
    JsonNode result = copy(body, cleared, 0);
    return result == null ? MAPPER.createObjectNode().put("type", RichTextSchema.DOC) : result;
  }

  /** A copy of the node, or null when the node is removed. */
  private static JsonNode copy(JsonNode node, Map<Long, Media> cleared, int depth) {
    if (depth > MAX_DEPTH) {
      return null;
    }
    if (!node.isObject()) {
      return node.deepCopy();
    }
    JsonNode type = node.get("type");
    if (type != null && type.isString() && RichTextSchema.IMAGE.equals(type.stringValue())) {
      return publicImage(node, cleared);
    }
    ObjectNode out = MAPPER.createObjectNode();
    for (String key : node.propertyNames()) {
      if (!key.equals("content")) {
        out.set(key, node.get(key).deepCopy());
      }
    }
    JsonNode content = node.get("content");
    if (content != null && content.isArray()) {
      ArrayNode children = MAPPER.createArrayNode();
      for (JsonNode child : content) {
        JsonNode copied = copy(child, cleared, depth + 1);
        if (copied != null) {
          children.add(copied);
        }
      }
      if (!children.isEmpty()) {
        out.set("content", children);
      }
    }
    return out;
  }

  private static JsonNode publicImage(JsonNode image, Map<Long, Media> cleared) {
    JsonNode attrs = image.get("attrs");
    JsonNode id = attrs == null ? null : attrs.get("mediaId");
    if (id == null || !id.isIntegralNumber() || !id.canConvertToLong()) {
      return null;
    }
    Media m = cleared.get(id.longValue());
    if (m == null) {
      return null;
    }
    ObjectNode out = MAPPER.createObjectNode().put("type", RichTextSchema.IMAGE);
    ObjectNode a = MAPPER.createObjectNode();
    a.put("src", MEDIA_URL + m.getId());
    putIfSet(a, "alt", m.getAltText());
    putIfSet(a, "caption", m.getCaption());
    putIfSet(a, "credit", m.getCredit());
    if (m.getWidth() != null) {
      a.put("width", m.getWidth());
    }
    if (m.getHeight() != null) {
      a.put("height", m.getHeight());
    }
    out.set("attrs", a);
    return out;
  }

  private static void putIfSet(ObjectNode node, String name, String value) {
    if (value != null && !value.isBlank()) {
      node.put(name, value);
    }
  }
}
