package com.ssasr.cms.component;

import static com.ssasr.cms.component.ConfigSchema.bool;
import static com.ssasr.cms.component.ConfigSchema.cells;
import static com.ssasr.cms.component.ConfigSchema.list;
import static com.ssasr.cms.component.ConfigSchema.object;
import static com.ssasr.cms.component.ConfigSchema.oneOf;
import static com.ssasr.cms.component.ConfigSchema.optional;
import static com.ssasr.cms.component.ConfigSchema.required;
import static com.ssasr.cms.component.ConfigSchema.text;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * A table of data imported from Excel or CSV in the Editor's browser (layout spec, Requirements 13.1 to 13.6): named
 * columns of one kind each, and rows of plain values. Text cells are read by Visitors and go to the claim check.
 */
@Component
public class DataTableComponent implements ComponentType {
  public static final String NAME = "DATA_TABLE";
  public static final int MAX_COLUMNS = 50;
  public static final int MAX_ROWS = 2000;
  public static final int MAX_CELL_TEXT = 1000;

  private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

  private static final ConfigSchema.ObjectSpec SCHEMA = object(
      optional("caption", text(300).visible()),
      required("columns", list(object(
          required("name", text(200).visible()),
          required("kind", oneOf("text", "number", "date", "boolean")),
          required("shown", bool())), 1, MAX_COLUMNS)),
      required("rows", list(cells(MAX_COLUMNS, MAX_CELL_TEXT).visible(), 0, MAX_ROWS)));

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public ConfigSchema.ObjectSpec schema() {
    return SCHEMA;
  }

  /** Every row as long as the columns, and every cell of the kind of its column or empty (Requirement 13.5). */
  @Override
  public Optional<ComponentValidator.Invalid> check(JsonNode config) {
    JsonNode columns = config.get("columns");
    JsonNode rows = config.get("rows");
    for (int r = 0; r < rows.size(); r++) {
      JsonNode row = rows.get(r);
      if (row.size() != columns.size()) {
        return Optional.of(new ComponentValidator.Invalid("rows[" + r + "]", "must have " + columns.size() + " cells, one per column"));
      }
      for (int c = 0; c < row.size(); c++) {
        String kind = columns.get(c).get("kind").stringValue();
        String problem = problem(kind, row.get(c));
        if (problem != null) {
          return Optional.of(new ComponentValidator.Invalid("rows[" + r + "][" + c + "]", problem));
        }
      }
    }
    return Optional.empty();
  }

  private static String problem(String kind, JsonNode cell) {
    if (cell.isNull()) {
      return null;
    }
    return switch (kind) {
      case "number" -> cell.isNumber() ? null : "must be a number, because its column holds numbers";
      case "boolean" -> cell.isBoolean() ? null : "must be true or false, because its column holds yes/no values";
      case "date" -> cell.isString() && realDate(cell.stringValue()) ? null : "must be a date as YYYY-MM-DD, because its column holds dates";
      default -> cell.isString() ? null : "must be text, because its column holds text";
    };
  }

  private static boolean realDate(String value) {
    if (!DATE.matcher(value).matches()) {
      return false;
    }
    try {
      LocalDate.parse(value);
      return true;
    } catch (DateTimeException e) {
      return false;
    }
  }
}
