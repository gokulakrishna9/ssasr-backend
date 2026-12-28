package com.ssasr.cms.testsupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** JSON for tests. */
public final class Json {

  public static final JsonMapper MAPPER = JsonMapper.builder().build();

  private Json() {}

  /** Parses JSON written with single quotes, which is easier to read in a Java string: {@code {'type':'doc'}}. */
  public static JsonNode of(String singleQuoted) {
    return MAPPER.readTree(singleQuoted.replace('\'', '"'));
  }

  /** Parses ordinary JSON. */
  public static JsonNode parse(String json) {
    return MAPPER.readTree(json);
  }

  public static JsonNode resource(String name) {
    try (var in = Json.class.getResourceAsStream("/" + name)) {
      if (in == null) {
        throw new IllegalArgumentException("No test resource " + name);
      }
      return MAPPER.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  public static String read(Path path) throws IOException {
    return Files.readString(path, StandardCharsets.UTF_8);
  }
}
