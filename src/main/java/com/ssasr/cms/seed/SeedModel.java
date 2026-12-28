package com.ssasr.cms.seed;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The seed data written by {@code tools/seed-generator}: {@code seed/pages.json}, {@code seed/media.json} and the image
 * files in {@code seed/media/}. The generator is the only author of these files; they are never edited by hand.
 */
public record SeedModel(List<SeedPage> pages, List<SeedMedia> media) {
  static final String PAGES = "seed/pages.json";
  static final String MEDIA = "seed/media.json";
  static final String MEDIA_DIR = "seed/media/";
  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  /** A page with its tab and sections. {@code path} is null for a LINK, which gets /_link/&lt;id&gt; when it is created. */
  public record SeedPage(
      String path,
      String kind,
      String site,
      String parentPath,
      String title,
      String menuLabel,
      int sortOrder,
      boolean showInMenu,
      String linkTarget,
      String metaDescription,
      List<SeedTab> tabs) {}

  public record SeedTab(String slug, String title, boolean hasCodeContent, List<SeedSection> sections) {}

  /** {@code body} is TipTap JSON whose image nodes carry {@code mediaRef} (a media file name) instead of a {@code mediaId}. */
  public record SeedSection(String placement, int sortOrder, String heading, boolean visible, JsonNode body) {}

  public record SeedMedia(
      String fileName,
      String originalName,
      String altText,
      String caption,
      String credit,
      boolean copyrightCleared,
      String copyrightNote) {}

  /** Reads the seed files from the class path. */
  public static SeedModel load() {
    return new SeedModel(read(PAGES, SeedPage.class), read(MEDIA, SeedMedia.class));
  }

  /** The bytes of one image file of the seed. */
  public static byte[] mediaFile(String fileName) {
    try (InputStream in = new ClassPathResource(MEDIA_DIR + fileName).getInputStream()) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException("Seed image file missing: " + fileName, e);
    }
  }

  private static <T> List<T> read(String resource, Class<T> type) {
    try (InputStream in = new ClassPathResource(resource).getInputStream()) {
      return MAPPER.readValue(in, MAPPER.getTypeFactory().constructCollectionType(List.class, type));
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read " + resource, e);
    }
  }
}