package com.ssasr.cms.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditLog;
import com.ssasr.cms.auth.Role;
import com.ssasr.cms.page.Page;
import com.ssasr.cms.page.PageRepository;
import com.ssasr.cms.page.PageSectionRepository;
import com.ssasr.cms.page.PageTabRepository;
import com.ssasr.cms.page.SectionMediaRepository;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.ImageSamples;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;
import tools.jackson.databind.JsonNode;

/** Requirement 8: upload, description, copyright clearing and delete of images, and how visitors get them. */
class MediaApiTest extends ApiTest {
  private static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");
  private static final LocalDateTime NOW_UTC = LocalDateTime.of(2030, 1, 1, 0, 0);

  @Autowired MediaRepository mediaRepo;
  @Autowired PageRepository pages;
  @Autowired PageTabRepository tabs;
  @Autowired PageSectionRepository sections;
  @Autowired SectionMediaRepository usage;

  private String editor;
  private String admin;
  private long editorId;
  private long adminId;

  @BeforeEach
  void signedIn() {
    clock.set(NOW);
    var e = newUser("editor@example.org", Role.EDITOR);
    var a = newUser("admin@example.org", Role.ADMIN);
    editorId = e.getId();
    adminId = a.getId();
    editor = accessTokenOf(e);
    admin = accessTokenOf(a);
  }

  // ---- helpers ----

  private WebTestClient.ResponseSpec upload(String token, byte[] bytes, String filename, String contentType) {
    MultipartBodyBuilder builder = new MultipartBodyBuilder();
    builder.part("file", new ByteArrayResource(bytes)).filename(filename).contentType(MediaType.parseMediaType(contentType));
    WebTestClient.RequestBodySpec request = web.post().uri("/api/v1/admin/media");
    if (token != null) {
      request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
    return request.body(BodyInserters.fromMultipartData(builder.build())).exchange();
  }

  private JsonNode uploadOk(byte[] bytes, String filename, String contentType) {
    return upload(editor, bytes, filename, contentType).expectStatus().isCreated()
        .expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  private JsonNode uploadPng() {
    return uploadOk(ImageSamples.png(8, 6), "photo.png", "image/png");
  }

  private WebTestClient.ResponseSpec put(String token, String uri, Map<String, ?> body) {
    return web.put().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange();
  }

  private JsonNode clear(long id, long version, boolean cleared) {
    return put(admin, "/api/v1/admin/media/" + id + "/copyright", Map.of("version", version, "cleared", cleared, "note", "Own photo"))
        .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  private List<String> filesOnDisk() {
    try (Stream<Path> files = Files.list(IMAGE_DIR)) {
      return files.map(p -> p.getFileName().toString()).sorted().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Set<String> newFilesSince(Set<String> before) {
    Set<String> now = new HashSet<>(filesOnDisk());
    now.removeAll(before);
    return now;
  }

  private Page pageUsing(String path, long mediaId) {
    Page page = pages.save(Fixtures.page(path)).block();
    var tab = tabs.save(Fixtures.tab(page.getId(), "main")).block();
    var section = sections.save(Fixtures.section(tab.getId(), 1)).block();
    usage.replace(section.getId(), Set.of(mediaId)).block();
    return page;
  }

  private LocalDateTime updatedAt(Page page) {
    return pages.findById(page.getId()).block().getUpdatedAt();
  }

  // ---- upload ----

  @Test
  void storesEachFormatUnderAGeneratedNameAsNotCleared() {
    Map<String, byte[]> samples = Map.of(
        "image/jpeg", ImageSamples.jpeg(10, 7),
        "image/png", ImageSamples.png(10, 7),
        "image/gif", ImageSamples.gif(10, 7),
        "image/webp", ImageSamples.webpLossy(10, 7));
    Set<String> extensions = new HashSet<>();
    samples.forEach((type, bytes) -> {
      JsonNode media = uploadOk(bytes, "my picture.bin", "application/octet-stream"); // the declared type is ignored
      assertThat(media.get("contentType").asString()).isEqualTo(type);
      assertThat(media.get("width").asInt()).isEqualTo(10);
      assertThat(media.get("height").asInt()).isEqualTo(7);
      assertThat(media.get("sizeBytes").asInt()).isEqualTo(bytes.length);
      assertThat(media.get("copyrightCleared").asBoolean()).isFalse();
      assertThat(media.get("url").isNull()).isTrue();
      assertThat(media.get("adminUrl").asString()).isEqualTo("/api/v1/admin/media/" + media.get("id").asLong() + "/file");
      assertThat(media.has("fileName")).isFalse();
      Media row = mediaRepo.findById(media.get("id").asLong()).block();
      assertThat(row.getFileName()).matches("[0-9a-f]{32}\\.(jpg|png|gif|webp)");
      assertThat(row.getCreatedBy()).isEqualTo(editorId);
      assertThat(filesOnDisk()).contains(row.getFileName());
      extensions.add(row.getFileName().substring(33));
    });
    assertThat(extensions).containsExactlyInAnyOrder("jpg", "png", "gif", "webp");
  }

  @Test
  void auditsTheUploadWithoutTheFileName() {
    JsonNode media = uploadPng();
    AuditLog row = auditRows().getLast();
    assertThat(row.getAction()).isEqualTo(AuditActions.CREATE);
    assertThat(row.getEntityType()).isEqualTo(AuditActions.MEDIA);
    assertThat(row.getEntityId()).isEqualTo(media.get("id").asLong());
    assertThat(row.getUserId()).isEqualTo(editorId);
    assertThat(row.getDetail()).doesNotContain("photo");
  }

  @Test
  void uploadNeedsASignedInUser() {
    Set<String> before = new HashSet<>(filesOnDisk());
    upload(null, ImageSamples.png(2, 2), "a.png", "image/png").expectStatus().isUnauthorized();
    assertThat(newFilesSince(before)).isEmpty();
  }

  @Test
  void aClientSuppliedNameNeverReachesThePath() {
    Set<String> before = new HashSet<>(filesOnDisk());
    for (String hostile : List.of("../../evil.png", "..\\..\\evil.png", "/etc/passwd", "C:\\Windows\\win.ini", "a\u0000b.png", "x/../y.png")) {
      JsonNode media = uploadOk(ImageSamples.png(3, 3), hostile, "image/png");
      assertThat(media.get("originalName").asString()).doesNotContain("/").doesNotContain("\\").doesNotContain("\u0000");
    }
    assertThat(newFilesSince(before)).hasSize(6).allSatisfy(name -> assertThat(name).matches("[0-9a-f]{32}\\.png"));
    // nothing was written next to the image directory either
    assertThat(IMAGE_DIR.getParent().resolve("evil.png")).doesNotExist();
  }

  @Test
  void keepsTheOriginalNameForDisplayOnly() {
    JsonNode media = uploadOk(ImageSamples.png(3, 3), "folder/My Photo.png", "image/png");
    assertThat(media.get("originalName").asString()).isEqualTo("My Photo.png");
  }

  @Test
  void refusesTextRenamedToPng() {
    Set<String> before = new HashSet<>(filesOnDisk());
    upload(editor, ImageSamples.text("not an image"), "fake.png", "image/png")
        .expectStatus().isBadRequest().expectBody().jsonPath("$.errors[0].field").isEqualTo("file");
    assertThat(newFilesSince(before)).isEmpty();
    assertThat(mediaRepo.count().block()).isZero();
  }

  @Test
  void refusesSvgAndEmptyAndTruncatedFiles() {
    upload(editor, ImageSamples.text("<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>"), "a.svg", "image/svg+xml")
        .expectStatus().isBadRequest();
    upload(editor, new byte[0], "empty.png", "image/png").expectStatus().isBadRequest();
    byte[] png = ImageSamples.png(30, 30);
    upload(editor, ImageSamples.head(png, png.length - 20), "cut.png", "image/png").expectStatus().isBadRequest();
    byte[] jpeg = ImageSamples.jpeg(30, 30);
    upload(editor, ImageSamples.head(jpeg, jpeg.length / 2), "cut.jpg", "image/jpeg").expectStatus().isBadRequest();
    assertThat(mediaRepo.count().block()).isZero();
  }

  @Test
  void refusesAnImageOver100Megapixels() {
    byte[] png = ImageSamples.png(2, 2);
    png[16] = 0x00; png[17] = 0x00; png[18] = 0x27; png[19] = 0x11; // width 10,001
    png[20] = 0x00; png[21] = 0x00; png[22] = 0x27; png[23] = 0x10; // height 10,000
    upload(editor, png, "huge.png", "image/png").expectStatus().isBadRequest();
  }

  @Test
  void aMissingFilePartIsABadRequest() {
    MultipartBodyBuilder builder = new MultipartBodyBuilder();
    builder.part("other", "text");
    web.post().uri("/api/v1/admin/media").header(HttpHeaders.AUTHORIZATION, "Bearer " + editor)
        .body(BodyInserters.fromMultipartData(builder.build())).exchange().expectStatus().isBadRequest();
  }

  @Test
  void aFileFieldThatIsNotAFileIsABadRequest() {
    MultipartBodyBuilder builder = new MultipartBodyBuilder();
    builder.part("file", "plain text value");
    web.post().uri("/api/v1/admin/media").header(HttpHeaders.AUTHORIZATION, "Bearer " + editor)
        .body(BodyInserters.fromMultipartData(builder.build())).exchange().expectStatus().isBadRequest();
  }

  @Test
  void acceptsExactly5MegabytesAndRefusesOneByteMore() {
    byte[] jpeg = ImageSamples.jpeg(20, 20);
    byte[] exact = Arrays.copyOf(jpeg, MediaService.MAX_BYTES); // bytes after the end marker are allowed
    byte[] over = Arrays.copyOf(jpeg, MediaService.MAX_BYTES + 1);
    uploadAndExpect(exact, 201);
    Set<String> before = new HashSet<>(filesOnDisk());
    uploadAndExpect(over, 413);
    assertThat(newFilesSince(before)).isEmpty();
  }

  @Test
  void aMuchLargerUploadIsStoppedWhileReading() {
    Set<String> before = new HashSet<>(filesOnDisk());
    upload(editor, Arrays.copyOf(ImageSamples.jpeg(20, 20), 9 * 1024 * 1024), "big.jpg", "image/jpeg")
        .expectStatus().isEqualTo(413);
    assertThat(newFilesSince(before)).isEmpty();
    assertThat(mediaRepo.count().block()).isZero();
  }

  private void uploadAndExpect(byte[] bytes, int status) {
    upload(editor, bytes, "x.jpg", "image/jpeg").expectStatus().isEqualTo(status);
  }

  // ---- visitors and editors fetching the file ----

  @Test
  void anUnclearedImageIsNotFoundForVisitorsAndVisibleToEditors() {
    byte[] bytes = ImageSamples.png(8, 6);
    JsonNode media = uploadOk(bytes, "p.png", "image/png");
    long id = media.get("id").asLong();

    web.get().uri("/api/v1/media/{id}", id).exchange().expectStatus().isNotFound();
    web.get().uri("/api/v1/media/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + editor)
        .exchange().expectStatus().isNotFound(); // the public address ignores who asks

    var seen = authed("GET", "/api/v1/admin/media/" + id + "/file", editor).exchange()
        .expectStatus().isOk()
        .expectHeader().contentType(MediaType.IMAGE_PNG)
        .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
        .expectHeader().valueEquals("Content-Disposition", "inline")
        .expectBody(byte[].class).returnResult();
    assertThat(seen.getResponseBody()).isEqualTo(bytes);

    authed("GET", "/api/v1/admin/media/" + id + "/file", null).exchange().expectStatus().isUnauthorized();
  }

  @Test
  void aClearedImageIsServedToVisitorsWithCacheAndSafetyHeaders() {
    byte[] bytes = ImageSamples.png(8, 6);
    JsonNode media = uploadOk(bytes, "p.png", "image/png");
    long id = media.get("id").asLong();
    JsonNode cleared = clear(id, media.get("version").asLong(), true);
    assertThat(cleared.get("url").asString()).isEqualTo("/api/v1/media/" + id);

    String fileName = mediaRepo.findById(id).block().getFileName();
    var result = web.get().uri("/api/v1/media/{id}", id).exchange()
        .expectStatus().isOk()
        .expectHeader().contentType(MediaType.IMAGE_PNG)
        .expectHeader().valueEquals(HttpHeaders.ETAG, "\"" + fileName + "\"")
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=86400")
        .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
        .expectHeader().valueEquals("Content-Disposition", "inline")
        .expectHeader().valueEquals("Content-Security-Policy", "default-src 'none'; sandbox")
        .expectBody(byte[].class).returnResult();
    assertThat(result.getResponseBody()).isEqualTo(bytes);
  }

  @Test
  void answers304WhenTheETagMatches() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    clear(id, media.get("version").asLong(), true);
    String etag = "\"" + mediaRepo.findById(id).block().getFileName() + "\"";

    web.get().uri("/api/v1/media/{id}", id).header(HttpHeaders.IF_NONE_MATCH, etag).exchange()
        .expectStatus().isNotModified()
        .expectHeader().valueEquals(HttpHeaders.ETAG, etag)
        .expectBody().isEmpty();
    web.get().uri("/api/v1/media/{id}", id).header(HttpHeaders.IF_NONE_MATCH, "W/" + etag).exchange().expectStatus().isNotModified();
    web.get().uri("/api/v1/media/{id}", id).header(HttpHeaders.IF_NONE_MATCH, "\"other\", " + etag).exchange().expectStatus().isNotModified();
    web.get().uri("/api/v1/media/{id}", id).header(HttpHeaders.IF_NONE_MATCH, "\"other\"").exchange().expectStatus().isOk();
  }

  @Test
  void withdrawingClearanceHidesTheImageAgain() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    JsonNode cleared = clear(id, media.get("version").asLong(), true);
    web.get().uri("/api/v1/media/{id}", id).exchange().expectStatus().isOk();
    JsonNode withdrawn = clear(id, cleared.get("version").asLong(), false);
    assertThat(withdrawn.get("url").isNull()).isTrue();
    web.get().uri("/api/v1/media/{id}", id).exchange().expectStatus().isNotFound();
  }

  @Test
  void aMissingImageAndAMissingFileAreBothNotFound() throws IOException {
    web.get().uri("/api/v1/media/{id}", 999_999).exchange().expectStatus().isNotFound();
    authed("GET", "/api/v1/admin/media/999999/file", editor).exchange().expectStatus().isNotFound();
    web.get().uri("/api/v1/media/not-a-number").exchange().expectStatus().isBadRequest();

    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    clear(id, media.get("version").asLong(), true);
    Files.delete(IMAGE_DIR.resolve(mediaRepo.findById(id).block().getFileName()));
    web.get().uri("/api/v1/media/{id}", id).exchange().expectStatus().isNotFound();
  }

  // ---- clearing ----

  @Test
  void onlyAnAdminMayClear() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    put(editor, "/api/v1/admin/media/" + id + "/copyright", Map.of("version", media.get("version").asLong(), "cleared", true))
        .expectStatus().isForbidden();
    assertThat(mediaRepo.findById(id).block().isCopyrightCleared()).isFalse();
  }

  @Test
  void clearingIsAudited() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    JsonNode cleared = clear(id, media.get("version").asLong(), true);
    assertThat(cleared.get("copyrightNote").asString()).isEqualTo("Own photo");
    clear(id, cleared.get("version").asLong(), false);
    List<AuditLog> trail = auditRows().stream().filter(r -> AuditActions.COPYRIGHT.equals(r.getAction())).toList();
    assertThat(trail).hasSize(2);
    assertThat(trail).allSatisfy(r -> {
      assertThat(r.getUserId()).isEqualTo(adminId);
      assertThat(r.getEntityType()).isEqualTo(AuditActions.MEDIA);
      assertThat(r.getEntityId()).isEqualTo(id);
    });
    assertThat(trail.get(0).getDetail()).isEqualTo("cleared");
    assertThat(trail.get(1).getDetail()).isEqualTo("withdrawn");
  }

  @Test
  void clearingNeedsABooleanAndAVersion() {
    JsonNode media = uploadPng();
    String uri = "/api/v1/admin/media/" + media.get("id").asLong() + "/copyright";
    put(admin, uri, Map.of("version", 0)).expectStatus().isBadRequest();
    put(admin, uri, Map.of("cleared", true)).expectStatus().isBadRequest();
    put(admin, uri, Map.of("version", 0, "cleared", true, "note", "x".repeat(501))).expectStatus().isBadRequest();
  }

  @Test
  void clearingAndWithdrawingTouchEveryPageThatUsesTheImageAndNoOther() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    Page using = pageUsing("/uses", id);
    Page other = pages.save(Fixtures.page("/other")).block();

    JsonNode cleared = clear(id, media.get("version").asLong(), true);
    assertThat(updatedAt(using)).isEqualTo(NOW_UTC);
    assertThat(updatedAt(other)).isEqualTo(Fixtures.T0);

    clock.set(NOW.plusSeconds(60));
    clear(id, cleared.get("version").asLong(), false);
    assertThat(updatedAt(using)).isEqualTo(NOW_UTC.plusSeconds(60));
    assertThat(updatedAt(other)).isEqualTo(Fixtures.T0);
  }

  @Test
  void anImageNoPageUsesCanBeClearedWithoutTouchingPages() {
    JsonNode media = uploadPng();
    Page other = pages.save(Fixtures.page("/other")).block();
    clear(media.get("id").asLong(), media.get("version").asLong(), true);
    assertThat(updatedAt(other)).isEqualTo(Fixtures.T0);
  }

  // ---- describing ----

  @Test
  void anEditorDescribesAnImageAndAltTextChangesTouchThePagesUsingIt() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    Page using = pageUsing("/uses", id);

    JsonNode updated = put(editor, "/api/v1/admin/media/" + id, Map.of(
        "version", media.get("version").asLong(), "altText", "  A red square ", "caption", "Caption", "credit", "Me"))
        .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(updated.get("altText").asString()).isEqualTo("A red square");
    assertThat(updated.get("caption").asString()).isEqualTo("Caption");
    assertThat(updated.get("credit").asString()).isEqualTo("Me");
    assertThat(updated.get("version").asLong()).isGreaterThan(media.get("version").asLong());
    assertThat(updatedAt(using)).isEqualTo(NOW_UTC);

    // caption only: the page output does not change
    clock.set(NOW.plusSeconds(60));
    put(editor, "/api/v1/admin/media/" + id, Map.of("version", updated.get("version").asLong(), "altText", "A red square", "caption", "New caption", "credit", "Me"))
        .expectStatus().isOk();
    assertThat(updatedAt(using)).isEqualTo(NOW_UTC);

    AuditLog last = auditRows().getLast();
    assertThat(last.getAction()).isEqualTo(AuditActions.UPDATE);
    assertThat(last.getDetail()).isEqualTo("changed caption").doesNotContain("New caption");
  }

  @Test
  void blankTextsAreStoredAsNothing() {
    JsonNode media = uploadPng();
    JsonNode updated = put(editor, "/api/v1/admin/media/" + media.get("id").asLong(), Map.of(
        "version", media.get("version").asLong(), "altText", "   ", "caption", ""))
        .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(updated.get("altText").isNull()).isTrue();
    assertThat(updated.get("caption").isNull()).isTrue();
  }

  @Test
  void aStaleVersionIsAConflict() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    long version = media.get("version").asLong();
    put(editor, "/api/v1/admin/media/" + id, Map.of("version", version, "altText", "first")).expectStatus().isOk();
    put(editor, "/api/v1/admin/media/" + id, Map.of("version", version, "altText", "second")).expectStatus().isEqualTo(409);
    put(admin, "/api/v1/admin/media/" + id + "/copyright", Map.of("version", version, "cleared", true)).expectStatus().isEqualTo(409);
    assertThat(mediaRepo.findById(id).block().getAltText()).isEqualTo("first");
    assertThat(mediaRepo.findById(id).block().isCopyrightCleared()).isFalse();
  }

  @Test
  void rejectsTooLongTextsAndAMissingVersion() {
    JsonNode media = uploadPng();
    String uri = "/api/v1/admin/media/" + media.get("id").asLong();
    long version = media.get("version").asLong();
    put(editor, uri, Map.of("version", version, "altText", "x".repeat(301))).expectStatus().isBadRequest();
    put(editor, uri, Map.of("version", version, "caption", "x".repeat(501))).expectStatus().isBadRequest();
    put(editor, uri, Map.of("version", version, "credit", "x".repeat(201))).expectStatus().isBadRequest();
    put(editor, uri, Map.of("altText", "no version")).expectStatus().isBadRequest();
    put(editor, "/api/v1/admin/media/999999", Map.of("version", 0)).expectStatus().isNotFound();
  }

  // ---- listing ----

  @Test
  void listsNewestFirstWithFiltersAndPaging() {
    JsonNode first = uploadOk(ImageSamples.png(2, 2), "alpha.png", "image/png");
    clock.advance(java.time.Duration.ofMinutes(1));
    JsonNode second = uploadOk(ImageSamples.png(2, 2), "beta.png", "image/png");
    clear(first.get("id").asLong(), first.get("version").asLong(), true);

    JsonNode all = authed("GET", "/api/v1/admin/media", editor).exchange().expectStatus().isOk()
        .expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(all.get("totalElements").asLong()).isEqualTo(2);
    assertThat(all.get("items").get(0).get("id").asLong()).isEqualTo(second.get("id").asLong());
    assertThat(all.toString()).doesNotContain("fileName");

    assertThat(authed("GET", "/api/v1/admin/media?cleared=true", editor).exchange().expectBody(JsonNode.class).returnResult()
        .getResponseBody().get("items")).hasSize(1);
    assertThat(authed("GET", "/api/v1/admin/media?cleared=false", editor).exchange().expectBody(JsonNode.class).returnResult()
        .getResponseBody().get("items").get(0).get("originalName").asString()).isEqualTo("beta.png");
    assertThat(authed("GET", "/api/v1/admin/media?q=alph", editor).exchange().expectBody(JsonNode.class).returnResult()
        .getResponseBody().get("totalElements").asLong()).isEqualTo(1);
    assertThat(authed("GET", "/api/v1/admin/media?page=1&size=1", editor).exchange().expectBody(JsonNode.class).returnResult()
        .getResponseBody().get("items").get(0).get("id").asLong()).isEqualTo(first.get("id").asLong());
    authed("GET", "/api/v1/admin/media?size=101", editor).exchange().expectStatus().isBadRequest();
  }

  @Test
  void readsOneImage() {
    JsonNode media = uploadPng();
    authed("GET", "/api/v1/admin/media/" + media.get("id").asLong(), editor).exchange().expectStatus().isOk()
        .expectBody().jsonPath("$.originalName").isEqualTo("photo.png");
    authed("GET", "/api/v1/admin/media/999999", editor).exchange().expectStatus().isNotFound();
    authed("GET", "/api/v1/admin/media/" + media.get("id").asLong(), null).exchange().expectStatus().isUnauthorized();
  }

  // ---- delete ----

  @Test
  void onlyAnAdminMayDelete() {
    JsonNode media = uploadPng();
    authed("DELETE", "/api/v1/admin/media/" + media.get("id").asLong(), editor).exchange().expectStatus().isForbidden();
    assertThat(mediaRepo.count().block()).isEqualTo(1);
  }

  @Test
  void deleteIsRefusedWhileASectionUsesTheImage() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    pageUsing("/uses", id);
    String fileName = mediaRepo.findById(id).block().getFileName();

    authed("DELETE", "/api/v1/admin/media/" + id, admin).exchange().expectStatus().isEqualTo(409);
    assertThat(mediaRepo.findById(id).block()).isNotNull();
    assertThat(filesOnDisk()).contains(fileName);
  }

  @Test
  void deleteRemovesTheRowTheFileAndAuditsIt() {
    JsonNode media = uploadPng();
    long id = media.get("id").asLong();
    String fileName = mediaRepo.findById(id).block().getFileName();
    assertThat(filesOnDisk()).contains(fileName);

    authed("DELETE", "/api/v1/admin/media/" + id, admin).exchange().expectStatus().isNoContent();
    assertThat(mediaRepo.findById(id).block()).isNull();
    assertThat(filesOnDisk()).doesNotContain(fileName);
    AuditLog last = auditRows().getLast();
    assertThat(last.getAction()).isEqualTo(AuditActions.DELETE);
    assertThat(last.getEntityId()).isEqualTo(id);
    authed("DELETE", "/api/v1/admin/media/" + id, admin).exchange().expectStatus().isNotFound();
  }
}
