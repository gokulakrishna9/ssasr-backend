package com.ssasr.cms.component;

import com.ssasr.cms.media.MediaKind;
import static com.ssasr.cms.component.ConfigSchema.bool;
import static com.ssasr.cms.component.ConfigSchema.cells;
import static com.ssasr.cms.component.ConfigSchema.integer;
import static com.ssasr.cms.component.ConfigSchema.isoDate;
import static com.ssasr.cms.component.ConfigSchema.link;
import static com.ssasr.cms.component.ConfigSchema.list;
import static com.ssasr.cms.component.ConfigSchema.media;
import static com.ssasr.cms.component.ConfigSchema.object;
import static com.ssasr.cms.component.ConfigSchema.oneOf;
import static com.ssasr.cms.component.ConfigSchema.optional;
import static com.ssasr.cms.component.ConfigSchema.required;
import static com.ssasr.cms.component.ConfigSchema.text;
import static com.ssasr.cms.component.ConfigSchema.variant;
import static com.ssasr.cms.component.ConfigSchema.when;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Layout spec, Property 3 (Requirements 11.3, 18.3): any configuration built from a type's schema is accepted, and any
 * single change outside the schema is refused with the path of that field.
 */
class ComponentConfigPropertyTest {
  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final Map<Long, MediaKind> MEDIA = Map.of(1L, MediaKind.IMAGE, 2L, MediaKind.IMAGE, 3L, MediaKind.IMAGE);
  private static final List<String> LINKS = List.of("https://ssasr.org/", "http://example.org/a?b=c", "mailto:info@ssasr.org", "tel:+918762261769", "/biophoton/about?tab=history");

  /** A type that uses every field spec, nested. */
  private static final ComponentType SAMPLE = new ComponentType() {
    private final ConfigSchema.ObjectSpec schema = object(
        required("title", text(40).visible()),
        optional("note", text(10)),
        required("count", integer(-5, 5)),
        required("on", bool()),
        required("mode", oneOf("A", "B", "C")),
        optional("day", isoDate()),
        optional("href", link()),
        required("items", list(object(
            required("picture", media(MediaKind.IMAGE, ConfigSchema.OnMissing.DROP_ITEM)),
            optional("label", text(20).visible()),
            optional("tags", list(oneOf("X", "Y"), 0, 3))), 1, 4)),
        optional("row", cells(5, 8)),
        optional("parts", list(variant("kind",
            when("WORDS", required("words", text(30).visible()), optional("href", link())),
            when("PICTURE", required("picture", media(MediaKind.IMAGE, ConfigSchema.OnMissing.NULL)), required("size", oneOf("S", "L")))), 0, 3)));

    @Override
    public String name() {
      return "SAMPLE";
    }

    @Override
    public ConfigSchema.ObjectSpec schema() {
      return schema;
    }
  };

  // ---- building a valid configuration from a schema ----

  private static JsonNode build(ConfigSchema.Spec spec, Random r) {
    return switch (spec) {
      case ConfigSchema.Text t -> MAPPER.getNodeFactory().stringNode(word(r, 1 + r.nextInt(Math.min(t.max(), 12))));
      case ConfigSchema.IntegerSpec i -> MAPPER.getNodeFactory().numberNode(i.min() + (long) r.nextInt((int) (i.max() - i.min() + 1)));
      case ConfigSchema.Bool b -> MAPPER.getNodeFactory().booleanNode(r.nextBoolean());
      case ConfigSchema.OneOf o -> MAPPER.getNodeFactory().stringNode(List.copyOf(o.values()).get(r.nextInt(o.values().size())));
      case ConfigSchema.IsoDate d -> MAPPER.getNodeFactory().stringNode(LocalDate.of(1990, 1, 1).plusDays(r.nextInt(20_000)).toString());
      case ConfigSchema.Link l -> MAPPER.getNodeFactory().stringNode(LINKS.get(r.nextInt(LINKS.size())));
      case ConfigSchema.MediaRef m -> MAPPER.getNodeFactory().numberNode(1L + r.nextInt(3));
      case ConfigSchema.Variant v -> build(List.copyOf(v.cases().values()).get(r.nextInt(v.cases().size())), r);
      case ConfigSchema.ObjectSpec o -> {
        ObjectNode out = MAPPER.createObjectNode();
        for (ConfigSchema.Field f : o.fields().values()) {
          if (f.required() || r.nextBoolean()) {
            out.set(f.name(), build(f.spec(), r));
          }
        }
        yield out;
      }
      case ConfigSchema.ListSpec l -> {
        ArrayNode out = MAPPER.createArrayNode();
        int n = l.min() + r.nextInt(Math.min(l.max(), l.min() + 3) - l.min() + 1);
        for (int i = 0; i < n; i++) {
          out.add(build(l.item(), r));
        }
        yield out;
      }
      case ConfigSchema.Cells c -> {
        ArrayNode out = MAPPER.createArrayNode();
        for (int i = 0; i < r.nextInt(c.maxItems() + 1); i++) {
          switch (r.nextInt(4)) {
            case 0 -> out.add(word(r, 1 + r.nextInt(c.maxText())));
            case 1 -> out.add(r.nextInt(1000) - 500);
            case 2 -> out.add(r.nextBoolean());
            default -> out.addNull();
          }
        }
        yield out;
      }
    };
  }

  private static String word(Random r, int length) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < length; i++) {
      b.append((char) ('a' + r.nextInt(26)));
    }
    return b.toString();
  }

  // ---- one change outside the schema ----

  /** A place in a built configuration: its path, its spec, and how to replace or extend it. */
  private record Spot(String path, ConfigSchema.Spec spec, JsonNode node, ObjectNode parent, String key, ArrayNode array, int index) {}

  private static void spots(ConfigSchema.Spec spec, JsonNode node, String path, ObjectNode parent, String key, ArrayNode array, int index, List<Spot> out) {
    if (spec instanceof ConfigSchema.Variant v) {
      // a variant is the object of the case it names, the naming field included
      spots(v.caseOf(node), node, path, parent, key, array, index, out);
      return;
    }
    out.add(new Spot(path, spec, node, parent, key, array, index));
    switch (spec) {
      case ConfigSchema.ObjectSpec o -> {
        for (ConfigSchema.Field f : o.fields().values()) {
          JsonNode child = node.get(f.name());
          if (child != null) {
            spots(f.spec(), child, path.isEmpty() ? f.name() : path + "." + f.name(), (ObjectNode) node, f.name(), null, -1, out);
          }
        }
      }
      case ConfigSchema.ListSpec l -> {
        for (int i = 0; i < node.size(); i++) {
          spots(l.item(), node.get(i), path + "[" + i + "]", null, null, (ArrayNode) node, i, out);
        }
      }
      default -> {}
    }
  }

  /** A value that breaks the spec, or null when the change is to the object itself (an unknown field). */
  private static JsonNode wrong(ConfigSchema.Spec spec, Random r) {
    return switch (spec) {
      case ConfigSchema.Text t -> r.nextBoolean() ? MAPPER.getNodeFactory().numberNode(7) : MAPPER.getNodeFactory().stringNode("x".repeat(t.max() + 1));
      case ConfigSchema.IntegerSpec i -> r.nextBoolean() ? MAPPER.getNodeFactory().numberNode(i.max() + 1) : MAPPER.getNodeFactory().stringNode("1");
      case ConfigSchema.Bool b -> MAPPER.getNodeFactory().stringNode("yes");
      case ConfigSchema.OneOf o -> MAPPER.getNodeFactory().stringNode("NOT_A_NAME");
      case ConfigSchema.IsoDate d -> MAPPER.getNodeFactory().stringNode(r.nextBoolean() ? "2021-02-30" : "30/01/2021");
      case ConfigSchema.Link l -> MAPPER.getNodeFactory().stringNode(r.nextBoolean() ? "javascript:alert(1)" : "//evil.example");
      case ConfigSchema.MediaRef m -> MAPPER.getNodeFactory().numberNode(r.nextBoolean() ? 999 : 0);
      case ConfigSchema.ListSpec l -> MAPPER.getNodeFactory().stringNode("not a list");
      case ConfigSchema.Cells c -> MAPPER.createObjectNode();
      case ConfigSchema.ObjectSpec o -> null;
      case ConfigSchema.Variant v -> null;
    };
  }

  @Property(tries = 300)
  void aConfigurationBuiltFromTheSchemaIsAccepted(@ForAll long seed) {
    JsonNode config = build(SAMPLE.schema(), new Random(seed));
    ComponentValidator.Result result = ComponentValidator.validate(SAMPLE, config, MEDIA);
    assertThat(result).as(config.toString()).isInstanceOf(ComponentValidator.Valid.class);
    // validating the stored form again changes nothing
    ComponentValidator.Valid valid = (ComponentValidator.Valid) result;
    ComponentValidator.Valid again = (ComponentValidator.Valid) ComponentValidator.validate(SAMPLE, valid.config(), MEDIA);
    assertThat(again.json()).isEqualTo(valid.json());
  }

  @Property(tries = 500)
  void oneChangeOutsideTheSchemaIsRefusedWithItsPath(@ForAll long seed) {
    Random r = new Random(seed);
    ObjectNode config = (ObjectNode) build(SAMPLE.schema(), r);
    List<Spot> all = new ArrayList<>();
    spots(SAMPLE.schema(), config, "", null, null, null, -1, all);
    Spot spot = all.get(r.nextInt(all.size()));
    JsonNode bad = wrong(spot.spec(), r);
    String expectedPath;
    if (bad == null) {
      ((ObjectNode) spot.node()).put("unknownField", 1);
      expectedPath = spot.path().isEmpty() ? "unknownField" : spot.path() + ".unknownField";
    } else if (spot.parent() != null) {
      spot.parent().set(spot.key(), bad);
      expectedPath = spot.path();
    } else {
      spot.array().set(spot.index(), bad);
      expectedPath = spot.path();
    }
    ComponentValidator.Result result = ComponentValidator.validate(SAMPLE, config, MEDIA);
    assertThat(result).as(config.toString()).isInstanceOf(ComponentValidator.Invalid.class);
    assertThat(((ComponentValidator.Invalid) result).path()).as(config.toString()).isEqualTo(expectedPath);
  }

  @Property(tries = 200)
  void anyCarouselBuiltFromItsSchemaWithItsRuleIsAccepted(@ForAll long seed) {
    Random r = new Random(seed);
    ObjectNode config = (ObjectNode) build(new CarouselComponent().schema(), r);
    if (!config.get("autoplay").booleanValue()) {
      config.remove("intervalSeconds"); // the carousel's own rule
    }
    assertThat(ComponentValidator.validate(new CarouselComponent(), config, MEDIA)).as(config.toString())
        .isInstanceOf(ComponentValidator.Valid.class);
  }
}
