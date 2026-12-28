package com.ssasr.cms.richtext;

import com.ssasr.cms.common.error.InvalidRequestException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Checks a section body against {@link RichTextSchema} and builds the form that is stored (Requirement 7).
 *
 * <p>One walk of the tree, in document order. The first problem found is reported, with the JSON path of the
 * element (for example {@code /content/3/content/0/marks/0/attrs/href}). A node of an unknown type, or of a type
 * that may not sit in its parent, is reported at {@code <node>/type}.
 *
 * <p>The stored form is <em>rebuilt</em> from what was validated, not copied from the request: only known fields
 * survive, attributes that are null are left out, empty {@code content} and {@code attrs} are left out, and
 * duplicate keys and odd spacing are gone. Validating the stored form again gives the same tree.
 *
 * <p>Pure: no database. Which images exist is passed in as a set of ids (see {@link RichTextService}).
 * It never throws for any input: a document that is not valid gives an {@link Invalid} result.
 */
public final class RichTextValidator {

  /** The limits of Requirement 7.1 and the design. Smaller ones can be given to a validator in tests. */
  public record Limits(int maxBytes, int maxDepth, int maxNodes) {
    public static final Limits DEFAULT = new Limits(200 * 1024, 12, 20_000);
  }

  public sealed interface Result permits Valid, Invalid {}

  /**
   * @param body     the form to store, as a tree
   * @param json     the same, as the text to store in the database
   * @param mediaIds the ids of the images the body uses
   */
  public record Valid(JsonNode body, String json, Set<Long> mediaIds) implements Result {}

  /** @param path JSON pointer of the element ({@code ""} for the whole document), @param message what is wrong */
  public record Invalid(String path, String message) implements Result {}

  public static final RichTextValidator DEFAULT = new RichTextValidator(Limits.DEFAULT);

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final int MAX_SHOWN = 40;

  private final Limits limits;

  public RichTextValidator(Limits limits) {
    this.limits = limits;
  }

  /** Thrown inside the walk to stop at the first problem. Carries no stack trace: it is control flow, not an error. */
  private static final class Stop extends RuntimeException {
    final Invalid problem;

    Stop(String path, String message) {
      super(message, null, false, false);
      this.problem = new Invalid(path, message);
    }
  }

  // ---------------------------------------------------------------------------------------------------------------

  public Result validate(JsonNode document, Set<Long> existingMediaIds) {
    try {
      Walk walk = new Walk(existingMediaIds);
      if (document == null || document.isMissingNode() || document.isNull()) {
        throw new Stop("", "is required");
      }
      ObjectNode canonical = walk.node(document, "", null, 1);
      String json = canonical.toString();
      if (json.getBytes(StandardCharsets.UTF_8).length > limits.maxBytes()) {
        return new Invalid("", "is larger than " + (limits.maxBytes() / 1024) + " KB");
      }
      return new Valid(canonical, json, Set.copyOf(walk.mediaIds));
    } catch (Stop stop) {
      return stop.problem;
    }
  }

  /** The default limits. */
  public static Result check(JsonNode document, Set<Long> existingMediaIds) {
    return DEFAULT.validate(document, existingMediaIds);
  }

  /**
   * Like {@link #check} but turns a problem into the HTTP 400 of Requirement 7.5: the failing path is the field,
   * prefixed with {@code body} (for example {@code body/content/3/type}).
   */
  public static Valid requireValid(JsonNode document, Set<Long> existingMediaIds) {
    Result result = check(document, existingMediaIds);
    if (result instanceof Invalid invalid) {
      throw InvalidRequestException.of("body" + invalid.path(), invalid.message());
    }
    return (Valid) result;
  }

  /**
   * The ids of images a document refers to, found without validating it, so the caller can ask the database which
   * of them exist before validating. Never throws; looks at no more than 100,000 nodes.
   */
  public static Set<Long> referencedMediaIds(JsonNode document) {
    Set<Long> ids = new HashSet<>();
    if (document == null) {
      return ids;
    }
    Deque<JsonNode> pending = new ArrayDeque<>();
    pending.push(document);
    int seen = 0;
    while (!pending.isEmpty() && seen++ < 100_000) {
      JsonNode node = pending.pop();
      if (!node.isObject()) {
        continue;
      }
      JsonNode type = node.get("type");
      if (type != null && type.isString() && RichTextSchema.IMAGE.equals(type.stringValue())) {
        JsonNode attrs = node.get("attrs");
        JsonNode id = attrs == null ? null : attrs.get("mediaId");
        if (id != null && id.isIntegralNumber() && id.canConvertToLong() && id.longValue() > 0) {
          ids.add(id.longValue());
        }
      }
      JsonNode content = node.get("content");
      if (content != null && content.isArray()) {
        content.forEach(pending::push);
      }
    }
    return ids;
  }

  // ---------------------------------------------------------------------------------------------------------------

  /** The state of one validation. */
  private final class Walk {

    private final Set<Long> existing;
    private final Set<Long> mediaIds = new HashSet<>();
    private int nodes;

    Walk(Set<Long> existing) {
      this.existing = existing;
    }

    ObjectNode node(JsonNode n, String path, String parentType, int depth) {
      if (depth > limits.maxDepth()) {
        throw new Stop(path, "is nested deeper than " + limits.maxDepth() + " levels");
      }
      if (++nodes > limits.maxNodes()) {
        throw new Stop(path, "the document has more than " + limits.maxNodes() + " nodes");
      }
      if (!n.isObject()) {
        throw new Stop(path, "must be an object");
      }

      JsonNode typeNode = n.get("type");
      if (typeNode == null || !typeNode.isString()) {
        throw new Stop(path + "/type", "is required");
      }
      String type = typeNode.stringValue();
      RichTextSchema.NodeSpec spec = RichTextSchema.node(type);
      if (spec == null) {
        throw new Stop(path + "/type", "node type '" + shown(type) + "' is not allowed");
      }
      if (parentType == null) {
        if (!RichTextSchema.DOC.equals(type)) {
          throw new Stop(path + "/type", "the document must be of type doc");
        }
      } else if (!RichTextSchema.node(parentType).children().contains(type)) {
        throw new Stop(path + "/type", "'" + type + "' is not allowed inside '" + parentType + "'");
      }

      Iterator<String> names = n.propertyNames().iterator();
      while (names.hasNext()) {
        String key = names.next();
        boolean known = switch (key) {
          case "type", "attrs" -> true;
          case "content" -> true; // checked below: leaves and text may not have it
          case "marks", "text" -> spec.isText();
          default -> false;
        };
        if (!known) {
          throw new Stop(pointer(path, key), "is not allowed here");
        }
      }

      ObjectNode out = MAPPER.createObjectNode();
      out.put("type", type);

      ObjectNode attrs = attributes(n.get("attrs"), spec.attrs(), path + "/attrs", path);
      if (RichTextSchema.IMAGE.equals(type)) {
        long id = attrs.get("mediaId").longValue();
        if (!existing.contains(id)) {
          throw new Stop(path + "/attrs/mediaId", "refers to an image that does not exist");
        }
        mediaIds.add(id);
      }
      if (!attrs.isEmpty()) {
        out.set("attrs", attrs);
      }

      JsonNode content = n.get("content");
      boolean hasContent = content != null && !content.isNull();
      if (hasContent && (spec.isLeaf() || spec.isText())) {
        throw new Stop(path + "/content", "is not allowed here");
      }
      if (hasContent) {
        if (!content.isArray()) {
          throw new Stop(path + "/content", "must be a list");
        }
        ArrayNode children = MAPPER.createArrayNode();
        for (int i = 0; i < content.size(); i++) {
          children.add(node(content.get(i), path + "/content/" + i, type, depth + 1));
        }
        if (!children.isEmpty()) {
          out.set("content", children);
        }
      }

      if (spec.isText()) {
        text(n, path, spec, out);
      }
      return out;
    }

    private void text(JsonNode n, String path, RichTextSchema.NodeSpec spec, ObjectNode out) {
      JsonNode marks = n.get("marks");
      if (marks != null && !marks.isNull()) {
        if (!marks.isArray()) {
          throw new Stop(path + "/marks", "must be a list");
        }
        ArrayNode outMarks = MAPPER.createArrayNode();
        Set<String> used = new HashSet<>();
        for (int i = 0; i < marks.size(); i++) {
          outMarks.add(mark(marks.get(i), path + "/marks/" + i, spec, used));
        }
        if (!outMarks.isEmpty()) {
          out.set("marks", outMarks);
        }
      }
      JsonNode text = n.get("text");
      if (text == null || !text.isString() || text.stringValue().isEmpty()) {
        throw new Stop(path + "/text", "must be text that is not empty");
      }
      out.put("text", text.stringValue());
    }

    private ObjectNode mark(JsonNode m, String path, RichTextSchema.NodeSpec textSpec, Set<String> used) {
      if (!m.isObject()) {
        throw new Stop(path, "must be an object");
      }
      JsonNode typeNode = m.get("type");
      if (typeNode == null || !typeNode.isString()) {
        throw new Stop(path + "/type", "is required");
      }
      String type = typeNode.stringValue();
      RichTextSchema.MarkSpec spec = RichTextSchema.mark(type);
      if (spec == null || !textSpec.marks().contains(type)) {
        throw new Stop(path + "/type", "mark '" + shown(type) + "' is not allowed");
      }
      if (!used.add(type)) {
        throw new Stop(path + "/type", "mark '" + type + "' is used twice on the same text");
      }
      for (Iterator<String> it = m.propertyNames().iterator(); it.hasNext(); ) {
        String key = it.next();
        if (!key.equals("type") && !key.equals("attrs")) {
          throw new Stop(pointer(path, key), "is not allowed here");
        }
      }
      ObjectNode out = MAPPER.createObjectNode();
      out.put("type", type);
      ObjectNode attrs = attributes(m.get("attrs"), spec.attrs(), path + "/attrs", path);
      if (!attrs.isEmpty()) {
        out.set("attrs", attrs);
      }
      return out;
    }

    /**
     * Checks an {@code attrs} object against the allowed attributes and returns the cleaned copy. An absent
     * {@code attrs}, an empty one and a null all mean "no attributes". A required attribute that is missing is
     * reported at its own path ({@code .../attrs/level}).
     */
    private ObjectNode attributes(JsonNode attrs, Map<String, RichTextSchema.AttrSpec> allowed, String attrsPath, String ownerPath) {
      ObjectNode clean = MAPPER.createObjectNode();
      if (attrs != null && !attrs.isNull()) {
        if (!attrs.isObject()) {
          throw new Stop(attrsPath, "must be an object");
        }
        for (Iterator<String> it = attrs.propertyNames().iterator(); it.hasNext(); ) {
          String name = it.next();
          RichTextSchema.AttrSpec spec = allowed.get(name);
          if (spec == null) {
            throw new Stop(pointer(attrsPath, name), "attribute '" + shown(name) + "' is not allowed");
          }
          JsonNode value = attrs.get(name);
          if (value.isNull() && !spec.required()) {
            continue; // the editor writes some attributes as null: not set, and left out of the stored form
          }
          String problem = spec.check().problem(value);
          if (problem != null) {
            throw new Stop(attrsPath + "/" + name, problem);
          }
          clean.set(name, normalised(value));
        }
      }
      for (RichTextSchema.AttrSpec spec : allowed.values()) {
        if (spec.required() && !clean.has(spec.name())) {
          throw new Stop(attrsPath + "/" + spec.name(), "is required");
        }
      }
      return clean;
    }
  }

  // ---------------------------------------------------------------------------------------------------------------

  /**
   * A whole number is stored as an int when it fits and as a long otherwise, whatever node type it arrived in, so
   * the stored text parses back to an equal tree. Other values are copied.
   */
  private static JsonNode normalised(JsonNode value) {
    if (value.isIntegralNumber()) {
      return value.canConvertToInt()
          ? MAPPER.getNodeFactory().numberNode(value.intValue())
          : MAPPER.getNodeFactory().numberNode(value.longValue());
    }
    return value.deepCopy();
  }

  /** Adds a key to a JSON pointer, escaping {@code ~} and {@code /} in the key, and cutting a long key short. */
  private static String pointer(String path, String key) {
    return path + "/" + shown(key).replace("~", "~0").replace("/", "~1");
  }

  /** A value the user wrote, made safe to show in a message: cut short, and without control characters. */
  private static String shown(String value) {
    String cleaned = value.codePoints()
        .map(c -> Character.isISOControl(c) ? '?' : c)
        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
        .toString();
    return cleaned.length() <= MAX_SHOWN ? cleaned : cleaned.substring(0, MAX_SHOWN) + "...";
  }
}
