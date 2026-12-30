package com.ssasr.cms.component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * The component types the backend knows (layout spec, Requirement 11.2). Two types with the same name, or a name
 * that cannot be stored, stop the start.
 */
@Component
public class ComponentRegistry {
  private static final Pattern NAME = Pattern.compile("[A-Z][A-Z0-9_]{0,39}");

  private final Map<String, ComponentType> types;

  public ComponentRegistry(List<ComponentType> beans) {
    Map<String, ComponentType> byName = new TreeMap<>();
    for (ComponentType type : beans) {
      if (!NAME.matcher(type.name()).matches()) {
        throw new IllegalStateException("Component type name must be 1 to 40 upper-case letters, digits or underscores: " + type.name());
      }
      ComponentType before = byName.put(type.name(), type);
      if (before != null) {
        throw new IllegalStateException("Two component types are named " + type.name() + ": "
            + before.getClass().getName() + " and " + type.getClass().getName());
      }
    }
    this.types = Collections.unmodifiableMap(byName);
  }

  public Optional<ComponentType> find(String name) {
    return Optional.ofNullable(name == null ? null : types.get(name));
  }

  /** The registered names, sorted. */
  public List<String> names() {
    return List.copyOf(types.keySet());
  }
}
