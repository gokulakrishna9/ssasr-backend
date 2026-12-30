package com.ssasr.cms.component;

import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * A kind of component an Editor can put in a section (layout spec, Requirement 11.2), for example a carousel. Each
 * type is a Spring bean; {@link ComponentRegistry} collects them. Adding a type is one bean with its schema and its
 * tests, plus its entry in the website's registry; no migration.
 */
public interface ComponentType {

  /** The name stored in {@code page_section.component_type}: upper case, letters, digits and underscores. */
  String name();

  /** What a configuration may contain. */
  ConfigSchema.ObjectSpec schema();

  /**
   * Rules the schema cannot express, checked on the normalised configuration after the schema passed. Empty when
   * the configuration is fine; otherwise the path of the field and what is wrong.
   */
  default Optional<ComponentValidator.Invalid> check(JsonNode config) {
    return Optional.empty();
  }
}
