package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.richtext.RichTextValidator.Invalid;
import com.ssasr.cms.richtext.RichTextValidator.Result;
import com.ssasr.cms.richtext.RichTextValidator.Valid;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import com.ssasr.cms.testsupport.RichTextGen;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiFunction;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.lifecycle.AfterProperty;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Feature: ssasr-backend, Properties 2 to 5 of the rich-text rules. Every property runs on many random documents;
 * jqwik prints the seed of a failing run so it can be replayed.
 */
class RichTextPropertyTest {

  private static final JsonNodeFactory F = JsonNodeFactory.instance;
  /** The images that "exist" in these tests. */
  private static final List<Long> MEDIA = List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L);
  private static final Set<Long> MEDIA_SET = Set.copyOf(MEDIA);

  // ---------------------------------------------------------------------------------------------------------------
  // Generators
  // ---------------------------------------------------------------------------------------------------------------

  @Provide
  Arbitrary<ObjectNode> validDocuments() {
    return Arbitraries.randomValue(random -> RichTextGen.validDocument(random, MEDIA));
  }

  @Provide
  Arbitrary<Mutated> mutatedDocuments() {
    return Arbitraries.randomValue(random -> {
      ObjectNode original = RichTextGen.validDocument(random, MEDIA);
      ObjectNode copy = original.deepCopy();
      List<Ref> refs = new ArrayList<>();
      collect(copy, "", null, refs);
      List<Mutation> mutations = new ArrayList<>(MUTATIONS);
      Collections.shuffle(mutations, random);
      for (Mutation mutation : mutations) {
        String path = mutation.apply(refs, random);
        if (path != null) {
          return new Mutated(original, copy, path, mutation.name());
        }
      }
      throw new IllegalStateException("no mutation applied"); // 'unknown key on the root' always applies
    });
  }

  @Provide
  Arbitrary<JsonNode> anyJson() {
    return Arbitraries.randomValue(random -> RichTextGen.anyJson(random, 5));
  }

  @Provide
  Arbitrary<JsonNode> damagedDocuments() {
    return Arbitraries.randomValue(random -> {
      ObjectNode doc = RichTextGen.validDocument(random, MEDIA);
      int edits = 1 + random.nextInt(3);
      for (int i = 0; i < edits; i++) {
        RichTextGen.corrupt(doc, random);
      }
      return doc;
    });
  }

  @Provide
  Arbitrary<ImagesAndMedia> imagesAndMedia() {
    return Arbitraries.randomValue(random -> {
      ObjectNode doc = RichTextGen.validDocument(random, MEDIA);
      Map<Long, Media> cleared = new HashMap<>();
      // Ids 1 to 6 exist; each is cleared or not. 7 and 8 do not exist at all.
      for (long id = 1; id <= 6; id++) {
        if (random.nextBoolean()) {
          Media m = Fixtures.media("f" + id + ".png");
          m.setId(id);
          m.setCopyrightCleared(true);
          m.setAltText("alt " + id);
          cleared.put(id, m);
        }
      }
      return new ImagesAndMedia(doc, cleared);
    });
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Property 2: valid documents are accepted, and the stored form parses back to an equal tree
  // ---------------------------------------------------------------------------------------------------------------

  /** Feature: ssasr-backend, Property 2: Any document built from the allowed vocabulary is accepted, and its stored form parses back to an equal tree. Validates: Requirements 7.1, 7.2 */
  @Property(tries = 500)
  void aDocumentBuiltFromTheAllowedVocabularyIsAcceptedAndItsStoredFormParsesBackEqual(@ForAll("validDocuments") ObjectNode doc) {
    Result result = RichTextValidator.check(doc, MEDIA_SET);

    assertThat(result).as("a valid document was refused: %s", result).isInstanceOf(Valid.class);
    Valid valid = (Valid) result;

    // The stored text parses back to the same tree.
    assertThat(Json.parse(valid.json())).isEqualTo(valid.body());
    // Validating the stored form again changes nothing (the form is canonical).
    Valid again = (Valid) RichTextValidator.check(valid.body(), MEDIA_SET);
    assertThat(again.body()).isEqualTo(valid.body());
    assertThat(again.json()).isEqualTo(valid.json());
    // The images reported are exactly the images in the document.
    assertThat(valid.mediaIds()).isEqualTo(imageIds(doc));
    // Nothing is stored that should not be: no null, no empty attrs, no empty content or marks, no editor-only field.
    assertCanonical(valid.body());
    assertThat(valid.json().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(RichTextValidator.Limits.DEFAULT.maxBytes());
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Property 3: any disallowed element is rejected, at its own path
  // ---------------------------------------------------------------------------------------------------------------

  /** Feature: ssasr-backend, Property 3: Adding any disallowed node, mark, attribute or link scheme anywhere in a valid document makes validation fail with the path of that element. Validates: Requirements 7.2 to 7.5 */
  @Property(tries = 1000)
  void aDisallowedElementAnywhereIsRejectedAtItsOwnPath(@ForAll("mutatedDocuments") Mutated mutated) {
    assertThat(RichTextValidator.check(mutated.original(), MEDIA_SET)).as("the document was valid before the change").isInstanceOf(Valid.class);

    Result result = RichTextValidator.check(mutated.document(), MEDIA_SET);

    assertThat(result).as("mutation '%s' was accepted: %s", mutated.description(), mutated.document()).isInstanceOf(Invalid.class);
    assertThat(((Invalid) result).path()).as("mutation '%s'", mutated.description()).isEqualTo(mutated.expectedPath());
    assertThat(((Invalid) result).message()).isNotBlank();
    MUTATION_COUNTS.computeIfAbsent(mutated.description(), k -> new LongAdder()).increment();
  }

  /** How often each kind of change was tried in Property 3, to prove that no kind was left out by chance. */
  private static final Map<String, LongAdder> MUTATION_COUNTS = new ConcurrentHashMap<>();

  @AfterProperty
  void everyKindOfChangeWasTriedOften() {
    if (MUTATION_COUNTS.isEmpty()) {
      return; // Property 3 has not run yet
    }
    assertThat(MUTATION_COUNTS.keySet()).as("kinds of change that were tried").containsExactlyInAnyOrderElementsOf(MUTATIONS.stream().map(Mutation::name).toList());
    MUTATION_COUNTS.forEach((kind, count) -> assertThat(count.sum()).as("times '%s' was tried", kind).isGreaterThanOrEqualTo(10));
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Property 4: validation never fails unexpectedly
  // ---------------------------------------------------------------------------------------------------------------

  /** Feature: ssasr-backend, Property 4: For arbitrary JSON input the validator returns a result and never throws or returns HTTP 500. Validates: Requirements 7.5, 12.1 */
  @Property(tries = 1000)
  void anyJsonAtAllGivesAResultAndNeverAnException(@ForAll("anyJson") JsonNode input) {
    assertAResult(input);
  }

  /** The same property, on documents that were valid and then damaged in a way nobody planned. */
  @Property(tries = 1000)
  void aDamagedDocumentGivesAResultAndNeverAnException(@ForAll("damagedDocuments") JsonNode input) {
    assertAResult(input);
  }

  private static void assertAResult(JsonNode input) {
    Result result = RichTextValidator.check(input, MEDIA_SET); // an exception here fails the property
    if (result instanceof Valid valid) {
      Valid again = (Valid) RichTextValidator.check(valid.body(), MEDIA_SET);
      assertThat(again.body()).isEqualTo(valid.body());
      assertCanonical(valid.body());
      assertThat(valid.json().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(RichTextValidator.Limits.DEFAULT.maxBytes());
      assertThat(MEDIA_SET).containsAll(valid.mediaIds());
    } else {
      Invalid invalid = (Invalid) result;
      assertThat(invalid.message()).isNotBlank();
      assertThat(invalid.path()).startsWith(invalid.path().isEmpty() ? "" : "/");
      assertThat(invalid.path().length()).as("a path stays short even for a long key").isLessThan(2_000);
      assertThat((invalid.path() + invalid.message()).chars().noneMatch(Character::isISOControl)).as("no control characters are echoed back").isTrue();
    }
    assertThat(RichTextValidator.referencedMediaIds(input)).isNotNull();
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Property 5: public bodies hide uncleared images
  // ---------------------------------------------------------------------------------------------------------------

  /** Feature: ssasr-backend, Property 5: A public body never contains an image node whose Media is uncleared or missing, and keeps every cleared one. Validates: Requirements 5.6 */
  @Property(tries = 500)
  void aPublicBodyHasNoUnclearedOrMissingImageAndKeepsEveryClearedOne(@ForAll("imagesAndMedia") ImagesAndMedia in) {
    String before = in.doc().toString();
    List<Long> inputImages = imageIdList(in.doc());

    JsonNode out = PublicBodyAssembler.transform(in.doc(), in.cleared());

    assertThat(in.doc().toString()).as("the stored body is not changed").isEqualTo(before);

    List<Long> shown = new ArrayList<>();
    for (JsonNode image : nodesOfType(out, "image")) {
      String src = image.get("attrs").get("src").stringValue();
      assertThat(src).startsWith("/api/v1/media/");
      long id = Long.parseLong(src.substring("/api/v1/media/".length()));
      assertThat(in.cleared()).as("image %d is shown but is not cleared", id).containsKey(id);
      assertThat(image.get("attrs").has("mediaId")).isFalse();
      shown.add(id);
    }
    // Every cleared image of the input is kept, once for each time it appears, in the same order.
    assertThat(shown).isEqualTo(inputImages.stream().filter(in.cleared()::containsKey).toList());
    // Nothing else is lost or added.
    assertThat(countNodes(out, false)).isEqualTo(countNodes(in.doc(), false));
    assertThat(out.toString()).doesNotContain("mediaId");
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Helpers for the properties
  // ---------------------------------------------------------------------------------------------------------------

  record ImagesAndMedia(ObjectNode doc, Map<Long, Media> cleared) {}

  record Mutated(ObjectNode original, ObjectNode document, String expectedPath, String description) {
    @Override
    public String toString() {
      return description + " at " + expectedPath;
    }
  }

  private static Set<Long> imageIds(JsonNode doc) {
    return new HashSet<>(imageIdList(doc));
  }

  private static List<Long> imageIdList(JsonNode doc) {
    List<Long> ids = new ArrayList<>();
    nodesOfType(doc, "image").forEach(n -> ids.add(n.get("attrs").get("mediaId").longValue()));
    return ids;
  }

  private static List<JsonNode> nodesOfType(JsonNode node, String type) {
    List<JsonNode> found = new ArrayList<>();
    if (node.isObject()) {
      if (node.has("type") && type.equals(node.get("type").stringValue())) {
        found.add(node);
      }
      if (node.has("content")) {
        node.get("content").forEach(child -> found.addAll(nodesOfType(child, type)));
      }
    }
    return found;
  }

  /** The number of nodes, counting images only when {@code includeImages}. */
  private static int countNodes(JsonNode node, boolean includeImages) {
    if (!node.isObject()) {
      return 0;
    }
    int count = !includeImages && "image".equals(node.path("type").stringValue("")) ? 0 : 1;
    if (node.has("content")) {
      for (JsonNode child : node.get("content")) {
        count += countNodes(child, includeImages);
      }
    }
    return count;
  }

  /** The stored form has no null, no empty attrs, content or marks, and none of the fields the editor writes as null. */
  private static void assertCanonical(JsonNode node) {
    if (node.isObject()) {
      for (String key : node.propertyNames()) {
        JsonNode value = node.get(key);
        assertThat(value.isNull()).as("null at %s in %s", key, node).isFalse();
        if (key.equals("attrs")) assertThat(value.isEmpty()).as("empty attrs in %s", node).isFalse();
        if (key.equals("content") || key.equals("marks")) assertThat(value.isEmpty()).as("empty %s in %s", key, node).isFalse();
        assertThat(key).isNotIn("colwidth", "align");
        assertCanonical(value);
      }
    } else if (node.isArray()) {
      node.forEach(RichTextPropertyTest::assertCanonical);
    }
  }

  // ---------------------------------------------------------------------------------------------------------------
  // The mutations: each adds exactly one disallowed element and says where the validator must report it
  // ---------------------------------------------------------------------------------------------------------------

  /** A node of the document, with its JSON path and the type of its parent. */
  record Ref(String path, ObjectNode node, String parentType) {
    String type() {
      return node.get("type").stringValue();
    }
  }

  private static void collect(ObjectNode node, String path, String parentType, List<Ref> into) {
    into.add(new Ref(path, node, parentType));
    JsonNode content = node.get("content");
    if (content != null && content.isArray()) {
      for (int i = 0; i < content.size(); i++) {
        if (content.get(i) instanceof ObjectNode child) {
          collect(child, path + "/content/" + i, node.get("type").stringValue(), into);
        }
      }
    }
  }

  /** Returns the path where the problem must be reported, or null when this change does not fit the document. */
  private interface Change extends BiFunction<List<Ref>, Random, String> {}

  private record Mutation(String name, Change change) {
    String apply(List<Ref> refs, Random r) {
      return change.apply(refs, r);
    }
  }

  private static final List<String> BAD_TYPES = List.of(
      "codeBlock", "script", "iframe", "taskList", "details", "mathematics", "Paragraph", "image2", "", "html", "div", "embed", "object");
  private static final List<String> BAD_KEYS = List.of("style", "class", "id", "html", "onclick", "innerHTML");
  private static final List<String> BAD_ATTRS = List.of("onclick", "style", "class", "textAlign", "src", "target", "rel", "data-x");
  private static final List<String> BAD_MARKS = List.of("code", "strike", "highlight", "textStyle", "subscript", "superscript");
  private static final List<String> BAD_HREFS = List.of(
      "javascript:alert(1)", "JavaScript:alert(1)", "java\tscript:alert(1)", "data:text/html,x", "//evil.example", "/\\evil.example",
      "vbscript:x", "file:///etc/passwd", "ftp://example.org", " https://example.org", "https://u:p@example.org", "", "about", "#top",
      "mailto:", "x".repeat(2_001));

  private static <T> T pick(List<T> list, Random r) {
    return list.get(r.nextInt(list.size()));
  }

  private static ObjectNode attrsOf(ObjectNode node) {
    JsonNode existing = node.get("attrs");
    return existing instanceof ObjectNode o ? o : node.putObject("attrs");
  }

  private static List<Ref> ofType(List<Ref> refs, String... types) {
    Set<String> wanted = Set.of(types);
    return refs.stream().filter(ref -> wanted.contains(ref.type())).toList();
  }

  /** Every mark of every text node: the text node, the index of the mark, the mark. */
  private record MarkRef(Ref text, int index, ObjectNode mark) {}

  private static List<MarkRef> marks(List<Ref> refs) {
    List<MarkRef> marks = new ArrayList<>();
    for (Ref ref : ofType(refs, "text")) {
      JsonNode list = ref.node().get("marks");
      if (list != null && list.isArray()) {
        for (int i = 0; i < list.size(); i++) {
          marks.add(new MarkRef(ref, i, (ObjectNode) list.get(i)));
        }
      }
    }
    return marks;
  }

  private static final List<Mutation> MUTATIONS = List.of(
      new Mutation("unknown node type", (refs, r) -> {
        List<Ref> targets = refs.stream().filter(ref -> ref.parentType() != null).toList();
        if (targets.isEmpty()) return null;
        Ref t = pick(targets, r);
        t.node().put("type", pick(BAD_TYPES, r));
        return t.path() + "/type";
      }),
      new Mutation("unknown key on a node", (refs, r) -> {
        Ref t = pick(refs, r);
        String key = pick(BAD_KEYS, r);
        t.node().put(key, "x");
        return t.path() + "/" + key;
      }),
      new Mutation("unknown attribute on a node", (refs, r) -> {
        Ref t = pick(refs, r);
        String key = pick(BAD_ATTRS, r);
        attrsOf(t.node()).put(key, "x");
        return t.path() + "/attrs/" + key;
      }),
      new Mutation("disallowed mark added", (refs, r) -> {
        List<Ref> texts = ofType(refs, "text");
        if (texts.isEmpty()) return null;
        Ref t = pick(texts, r);
        JsonNode existing = t.node().get("marks");
        ArrayNode marks = existing instanceof ArrayNode a ? a : t.node().putArray("marks");
        marks.add(F.objectNode().put("type", pick(BAD_MARKS, r)));
        return t.path() + "/marks/" + (marks.size() - 1) + "/type";
      }),
      new Mutation("unknown attribute on a mark", (refs, r) -> {
        List<MarkRef> all = marks(refs);
        if (all.isEmpty()) return null;
        MarkRef m = pick(all, r);
        String key = pick(List.of("target", "rel", "class", "style", "onclick"), r);
        attrsOf(m.mark()).put(key, "x");
        return m.text().path() + "/marks/" + m.index() + "/attrs/" + key;
      }),
      new Mutation("link address not allowed", (refs, r) -> {
        List<MarkRef> links = marks(refs).stream().filter(m -> m.mark().get("type").stringValue().equals("link")).toList();
        if (links.isEmpty()) return null;
        MarkRef m = pick(links, r);
        ((ObjectNode) m.mark().get("attrs")).put("href", pick(BAD_HREFS, r));
        return m.text().path() + "/marks/" + m.index() + "/attrs/href";
      }),
      new Mutation("a node type that may not sit in its parent", (refs, r) -> {
        List<Ref> parents = refs.stream().filter(ref -> !RichTextSchema.node(ref.type()).isLeaf() && !RichTextSchema.node(ref.type()).isText()).toList();
        Ref parent = pick(parents, r);
        List<String> notAllowed = RichTextSchema.NODES.keySet().stream()
            .filter(type -> !RichTextSchema.node(parent.type()).children().contains(type)).sorted().toList();
        JsonNode existing = parent.node().get("content");
        ArrayNode content = existing instanceof ArrayNode a ? a : parent.node().putArray("content");
        int index = r.nextInt(content.size() + 1);
        content.insert(index, F.objectNode().put("type", pick(notAllowed, r)));
        return parent.path() + "/content/" + index + "/type";
      }),
      new Mutation("heading level out of range", (refs, r) -> {
        List<Ref> headings = ofType(refs, "heading");
        if (headings.isEmpty()) return null;
        Ref h = pick(headings, r);
        List<JsonNode> bad = List.of(F.numberNode(1), F.numberNode(2), F.numberNode(5), F.numberNode(6), F.numberNode(0), F.numberNode(-1),
            F.numberNode(3.5), F.stringNode("3"), F.nullNode(), F.booleanNode(true));
        attrsOf(h.node()).set("level", pick(bad, r));
        return h.path() + "/attrs/level";
      }),
      new Mutation("table span out of range", (refs, r) -> {
        List<Ref> cells = ofType(refs, "tableCell", "tableHeader");
        if (cells.isEmpty()) return null;
        Ref c = pick(cells, r);
        String which = r.nextBoolean() ? "colspan" : "rowspan";
        List<JsonNode> bad = List.of(F.numberNode(0), F.numberNode(21), F.numberNode(-5), F.numberNode(1.5), F.stringNode("2"));
        ObjectNode attrs = attrsOf(c.node());
        attrs.remove(List.of("colspan", "rowspan")); // so the bad one is the only span
        attrs.set(which, pick(bad, r));
        return c.path() + "/attrs/" + which;
      }),
      new Mutation("image with a free address", (refs, r) -> {
        List<Ref> images = ofType(refs, "image");
        if (images.isEmpty()) return null;
        Ref i = pick(images, r);
        String key = pick(List.of("src", "alt", "title", "width"), r);
        attrsOf(i.node()).put(key, "https://evil.example/x.png");
        return i.path() + "/attrs/" + key;
      }),
      new Mutation("image that does not exist or has a bad id", (refs, r) -> {
        List<Ref> images = ofType(refs, "image");
        if (images.isEmpty()) return null;
        Ref i = pick(images, r);
        switch (r.nextInt(4)) {
          case 0 -> attrsOf(i.node()).put("mediaId", 424_242L);
          case 1 -> attrsOf(i.node()).put("mediaId", "5");
          case 2 -> attrsOf(i.node()).put("mediaId", 0);
          default -> i.node().remove("attrs");
        }
        return i.path() + "/attrs/mediaId";
      }),
      new Mutation("content inside a node that has none", (refs, r) -> {
        List<Ref> leaves = refs.stream().filter(ref -> RichTextSchema.node(ref.type()).isLeaf() || ref.type().equals("text")).toList();
        if (leaves.isEmpty()) return null;
        Ref l = pick(leaves, r);
        l.node().putArray("content");
        return l.path() + "/content";
      }),
      new Mutation("empty text", (refs, r) -> {
        List<Ref> texts = ofType(refs, "text");
        if (texts.isEmpty()) return null;
        Ref t = pick(texts, r);
        t.node().put("text", "");
        return t.path() + "/text";
      }),
      new Mutation("ordered list start or type not allowed", (refs, r) -> {
        List<Ref> lists = ofType(refs, "orderedList");
        if (lists.isEmpty()) return null;
        Ref l = pick(lists, r);
        ObjectNode attrs = attrsOf(l.node());
        attrs.remove(List.of("start", "type"));
        if (r.nextBoolean()) {
          attrs.put("start", 0);
          return l.path() + "/attrs/start";
        }
        attrs.put("type", "a");
        return l.path() + "/attrs/type";
      }),
      new Mutation("the same mark twice on one text", (refs, r) -> {
        List<MarkRef> all = marks(refs);
        if (all.isEmpty()) return null;
        MarkRef m = pick(all, r);
        ArrayNode list = (ArrayNode) m.text().node().get("marks");
        list.add(m.mark().deepCopy());
        return m.text().path() + "/marks/" + (list.size() - 1) + "/type";
      }));
}
