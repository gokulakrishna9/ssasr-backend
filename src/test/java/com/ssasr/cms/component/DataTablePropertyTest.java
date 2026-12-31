package com.ssasr.cms.component;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.media.MediaKind;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Layout spec, Property 4 (Requirements 13.5, 18.9): any Table_Data within the limits is accepted, and any table with
 * a wrong value kind, uneven rows or over a limit is refused with its path.
 */
class DataTablePropertyTest {
  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final DataTableComponent TABLE = new DataTableComponent();
  private static final List<String> KINDS = List.of("text", "number", "date", "boolean");

  private static JsonNode cell(String kind, Random r) {
    if (r.nextInt(8) == 0) {
      return MAPPER.nullNode(); // an empty cell fits every kind
    }
    return switch (kind) {
      case "number" -> r.nextBoolean() ? MAPPER.getNodeFactory().numberNode(r.nextInt(100_000) - 50_000) : MAPPER.getNodeFactory().numberNode(r.nextDouble() * 1000);
      case "date" -> MAPPER.getNodeFactory().stringNode(LocalDate.of(1950, 1, 1).plusDays(r.nextInt(40_000)).toString());
      case "boolean" -> MAPPER.getNodeFactory().booleanNode(r.nextBoolean());
      default -> MAPPER.getNodeFactory().stringNode("cell " + r.nextInt(1000));
    };
  }

  private static ObjectNode table(Random r, int columns, int rows) {
    ObjectNode t = MAPPER.createObjectNode();
    if (r.nextBoolean()) {
      t.put("caption", "Instruments");
    }
    ArrayNode cols = t.putArray("columns");
    for (int c = 0; c < columns; c++) {
      cols.addObject().put("name", "Column " + (c + 1)).put("kind", KINDS.get(r.nextInt(KINDS.size()))).put("shown", r.nextBoolean());
    }
    ArrayNode data = t.putArray("rows");
    for (int i = 0; i < rows; i++) {
      ArrayNode row = data.addArray();
      for (int c = 0; c < columns; c++) {
        row.add(cell(cols.get(c).get("kind").stringValue(), r));
      }
    }
    return t;
  }

  private static ComponentValidator.Result check(JsonNode t) {
    return ComponentValidator.validate(TABLE, t, Map.<Long, MediaKind>of());
  }

  private static String refusedPath(JsonNode t) {
    ComponentValidator.Result result = check(t);
    assertThat(result).as(t.toString()).isInstanceOf(ComponentValidator.Invalid.class);
    return ((ComponentValidator.Invalid) result).path();
  }

  @Property(tries = 200)
  void aTableWithinTheLimitsIsAccepted(@ForAll long seed, @ForAll @IntRange(min = 1, max = 12) int columns, @ForAll @IntRange(min = 0, max = 40) int rows) {
    JsonNode t = table(new Random(seed), columns, rows);
    assertThat(check(t)).as(t.toString()).isInstanceOf(ComponentValidator.Valid.class);
  }

  @Property(tries = 300)
  void aCellOfTheWrongKindIsRefusedWithItsPath(@ForAll long seed, @ForAll @IntRange(min = 1, max = 8) int columns, @ForAll @IntRange(min = 1, max = 20) int rows) {
    Random r = new Random(seed);
    ObjectNode t = table(r, columns, rows);
    int row = r.nextInt(rows);
    int col = r.nextInt(columns);
    String kind = t.get("columns").get(col).get("kind").stringValue();
    JsonNode wrong = switch (kind) {
      case "number" -> MAPPER.getNodeFactory().stringNode("12");
      case "date" -> MAPPER.getNodeFactory().stringNode(r.nextBoolean() ? "2021-02-30" : "30/01/2021");
      case "boolean" -> MAPPER.getNodeFactory().stringNode("yes");
      default -> MAPPER.getNodeFactory().numberNode(7);
    };
    ((ArrayNode) t.get("rows").get(row)).set(col, wrong);
    assertThat(refusedPath(t)).isEqualTo("rows[" + row + "][" + col + "]");
  }

  @Property(tries = 200)
  void anUnevenRowIsRefusedWithItsPath(@ForAll long seed, @ForAll @IntRange(min = 2, max = 8) int columns, @ForAll @IntRange(min = 1, max = 20) int rows) {
    Random r = new Random(seed);
    ObjectNode t = table(r, columns, rows);
    int row = r.nextInt(rows);
    ArrayNode cells = (ArrayNode) t.get("rows").get(row);
    if (r.nextBoolean()) {
      cells.remove(cells.size() - 1);
    } else {
      cells.addNull();
    }
    assertThat(refusedPath(t)).isEqualTo("rows[" + row + "]");
  }

  @Property(tries = 100)
  void aCellThatIsNotAPlainValueIsRefusedWithItsPath(@ForAll long seed) {
    Random r = new Random(seed);
    ObjectNode t = table(r, 3, 5);
    int row = r.nextInt(5);
    int col = r.nextInt(3);
    ((ArrayNode) t.get("rows").get(row)).set(col, r.nextBoolean() ? MAPPER.createObjectNode() : MAPPER.createArrayNode());
    assertThat(refusedPath(t)).isEqualTo("rows[" + row + "][" + col + "]");
  }

  @Test
  void overALimitIsRefusedWithThePathOfTheList() {
    Random r = new Random(1);
    assertThat(refusedPath(table(r, DataTableComponent.MAX_COLUMNS + 1, 1))).isEqualTo("columns");
    assertThat(refusedPath(table(r, 1, DataTableComponent.MAX_ROWS + 1))).isEqualTo("rows");
    ObjectNode longText = table(r, 1, 1);
    longText.withArray("columns").set(0, MAPPER.createObjectNode().put("name", "Notes").put("kind", "text").put("shown", true));
    ((ArrayNode) longText.get("rows").get(0)).set(0, MAPPER.getNodeFactory().stringNode("x".repeat(DataTableComponent.MAX_CELL_TEXT + 1)));
    assertThat(refusedPath(longText)).isEqualTo("rows[0][0]");
    assertThat(refusedPath(table(r, 0, 0))).isEqualTo("columns");
    // the most rows and columns are accepted
    assertThat(check(table(r, DataTableComponent.MAX_COLUMNS, 3))).isInstanceOf(ComponentValidator.Valid.class);
    assertThat(check(table(r, 2, DataTableComponent.MAX_ROWS))).isInstanceOf(ComponentValidator.Valid.class);
  }

  @Test
  void textCellsColumnNamesAndTheCaptionAreTextVisitorsRead() {
    ObjectNode t = MAPPER.createObjectNode().put("caption", "A clinical study");
    t.putArray("columns").addObject().put("name", "Result").put("kind", "text").put("shown", true);
    t.putArray("rows").addArray().add("patent pending");
    var valid = (ComponentValidator.Valid) check(t);
    assertThat(valid.visibleTexts()).containsExactly("A clinical study", "Result", "patent pending");
    assertThat(ComponentValidator.visibleTexts(TABLE, t)).containsExactly("A clinical study", "Result", "patent pending");
  }
}
