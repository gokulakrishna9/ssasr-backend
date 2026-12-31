package com.ssasr.cms.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.auth.Role;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.FileSamples;
import com.ssasr.cms.testsupport.ImageSamples;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirements 12.1 to 12.5 and 12.8: videos and documents in the media library, and how visitors get them. */
class VideoApiTest extends ApiTest {
  @Autowired MediaRepository mediaRepo;
  @Autowired com.ssasr.cms.common.config.SsasrProperties properties;

  private String editor;
  private String admin;

  @BeforeEach
  void signedIn() {
    clock.set(Instant.parse("2030-01-01T00:00:00Z"));
    editor = accessTokenOf(newUser("editor@example.org", Role.EDITOR));
    admin = accessTokenOf(newUser("admin@example.org", Role.ADMIN));
  }

  // ---- helpers ----

  private WebTestClient.ResponseSpec uploadFile(String token, byte[] bytes, String name, String contentType) {
    return web.post().uri(b -> b.path("/api/v1/admin/media/files").queryParam("name", name).build())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .contentType(MediaType.parseMediaType(contentType)).bodyValue(bytes).exchange();
  }

  private JsonNode uploaded(byte[] bytes, String name, String contentType) {
    return uploadFile(editor, bytes, name, contentType).expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  private JsonNode put(String token, String uri, Map<String, ?> body, int status) {
    return web.put().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
        .bodyValue(body).exchange().expectStatus().isEqualTo(status).expectBody(JsonNode.class).returnResult().getResponseBody();
  }

  private JsonNode clear(long id) {
    long version = mediaRepo.findById(id).block().getVersion();
    return put(admin, "/api/v1/admin/media/" + id + "/copyright", Map.of("version", version, "cleared", true), 200);
  }

  private JsonNode describe(long id, String title, Long poster, int status) {
    Map<String, Object> body = new HashMap<>();
    body.put("version", mediaRepo.findById(id).block().getVersion());
    body.put("title", title);
    body.put("description", "A walk through the lab");
    body.put("posterMediaId", poster);
    return put(editor, "/api/v1/admin/media/" + id, body, status);
  }

  private JsonNode setKey(String token, long id, String key, int status) {
    Map<String, Object> body = new HashMap<>();
    body.put("version", mediaRepo.findById(id).block().getVersion());
    body.put("key", key);
    return put(token, "/api/v1/admin/media/" + id + "/key", body, status);
  }

  private List<String> filesOnDisk() throws IOException {
    try (Stream<Path> s = Files.list(Path.of(properties.imageDir()))) {
      return s.map(p -> p.getFileName().toString()).toList();
    }
  }

  // ---- upload ----

  @Test
  void uploadsMp4WebmAndPdfAsStreamsAndDecidesTheKindFromTheBytes() {
    JsonNode mp4 = uploaded(FileSamples.mp4(50_000), "Lab tour.mp4", "application/octet-stream");
    assertThat(mp4.get("kind").stringValue()).isEqualTo("VIDEO");
    assertThat(mp4.get("contentType").stringValue()).isEqualTo("video/mp4");
    assertThat(mp4.get("sizeBytes").longValue()).isEqualTo(50_000);
    assertThat(mp4.get("originalName").stringValue()).isEqualTo("Lab tour.mp4");
    assertThat(mp4.get("copyrightCleared").booleanValue()).isFalse();
    assertThat(mp4.get("url").isNull()).isTrue();

    // the declared type does not matter: a WebM file sent as "video/mp4" is a WebM file
    assertThat(uploaded(FileSamples.webm(20_000), "clip.mp4", "video/mp4").get("contentType").stringValue()).isEqualTo("video/webm");
    JsonNode pdf = uploaded(FileSamples.pdf(10_000), "report.pdf", "application/pdf");
    assertThat(pdf.get("kind").stringValue()).isEqualTo("DOCUMENT");
    Media stored = mediaRepo.findById(pdf.get("id").longValue()).block();
    assertThat(stored.getFileName()).matches("[0-9a-f]{32}\\.pdf");
  }

  @Test
  void refusesImagesAndOtherFilesOnTheFileUploadAndLeavesNoFile() throws IOException {
    List<String> before = filesOnDisk();
    for (byte[] bytes : List.of(ImageSamples.png(5, 5), "<html>video</html>".getBytes(), FileSamples.ebml("matroska", 3000))) {
      JsonNode problem = uploadFile(editor, bytes, "x.mp4", "video/mp4").expectStatus().isBadRequest()
          .expectBody(JsonNode.class).returnResult().getResponseBody();
      assertThat(problem.get("errors").get(0).get("field").stringValue()).isEqualTo("file");
    }
    assertThat(filesOnDisk()).containsExactlyInAnyOrderElementsOf(before);
    assertThat(mediaRepo.count().block()).isZero();
  }

  @Test
  void needsASignedInUser() {
    web.post().uri("/api/v1/admin/media/files").contentType(MediaType.APPLICATION_OCTET_STREAM).bodyValue(FileSamples.mp4(100))
        .exchange().expectStatus().isUnauthorized();
  }

  // ---- serving ----

  @Test
  void anUnclearedVideoIsNotServedAndAClearedOneAnswersRangeRequests() {
    byte[] bytes = FileSamples.mp4(10_000);
    long id = uploaded(bytes, "tour.mp4", "video/mp4").get("id").longValue();
    web.get().uri("/api/v1/media/" + id).exchange().expectStatus().isNotFound();
    clear(id);

    var full = web.get().uri("/api/v1/media/" + id).exchange().expectStatus().isOk()
        .expectHeader().contentType("video/mp4")
        .expectHeader().valueEquals("Accept-Ranges", "bytes")
        .expectBody(byte[].class).returnResult();
    assertThat(full.getResponseBody()).isEqualTo(bytes);

    byte[] part = web.get().uri("/api/v1/media/" + id).header(HttpHeaders.RANGE, "bytes=100-199").exchange()
        .expectStatus().isEqualTo(206)
        .expectHeader().valueEquals(HttpHeaders.CONTENT_RANGE, "bytes 100-199/10000")
        .expectBody(byte[].class).returnResult().getResponseBody();
    assertThat(part).isEqualTo(Arrays.copyOfRange(bytes, 100, 200));

    web.get().uri("/api/v1/media/" + id).header(HttpHeaders.RANGE, "bytes=20000-").exchange().expectStatus().isEqualTo(416);
  }

  // ---- description ----

  @Test
  void aVideoHasATitleADescriptionAndAnImageAsPoster() {
    long video = uploaded(FileSamples.mp4(5_000), "tour.mp4", "video/mp4").get("id").longValue();
    long other = uploaded(FileSamples.webm(5_000), "other.webm", "video/webm").get("id").longValue();
    Media image = com.ssasr.cms.testsupport.Fixtures.media("a".repeat(32) + ".png");
    long poster = mediaRepo.save(image).block().getId();

    JsonNode saved = describe(video, "  Lab tour ", poster, 200);
    assertThat(saved.get("title").stringValue()).isEqualTo("Lab tour");
    assertThat(saved.get("description").stringValue()).isEqualTo("A walk through the lab");
    assertThat(saved.get("posterMediaId").longValue()).isEqualTo(poster);

    assertThat(describe(video, "Lab tour", other, 400).get("errors").get(0).get("field").stringValue()).isEqualTo("posterMediaId");
    assertThat(describe(poster, "An image", video, 400).get("errors").get(0).get("message").stringValue()).isEqualTo("only a video has a poster");
  }

  @Test
  void theLibraryFiltersByKind() {
    uploaded(FileSamples.mp4(1_000), "a.mp4", "video/mp4");
    uploaded(FileSamples.pdf(1_000), "b.pdf", "application/pdf");
    JsonNode videos = web.get().uri("/api/v1/admin/media?kind=VIDEO").header(HttpHeaders.AUTHORIZATION, "Bearer " + editor).exchange()
        .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(videos.get("totalElements").longValue()).isEqualTo(1);
    assertThat(videos.get("items").get(0).get("kind").stringValue()).isEqualTo("VIDEO");
  }

  // ---- keys ----

  @Test
  void onlyAnAdminSetsAKeyAndAKeyIsUnique() {
    long first = uploaded(FileSamples.mp4(1_000), "a.mp4", "video/mp4").get("id").longValue();
    long second = uploaded(FileSamples.mp4(1_000), "b.mp4", "video/mp4").get("id").longValue();
    setKey(editor, first, "lab-tour", 403);
    assertThat(setKey(admin, first, "lab-tour", 200).get("key").stringValue()).isEqualTo("lab-tour");
    setKey(admin, second, "lab-tour", 409);
    assertThat(setKey(admin, second, "Lab Tour", 400).get("errors").get(0).get("field").stringValue()).isEqualTo("key");
    // taking the key away frees it for another file
    assertThat(setKey(admin, first, null, 200).get("key").isNull()).isTrue();
    assertThat(setKey(admin, second, "lab-tour", 200).get("key").stringValue()).isEqualTo("lab-tour");
    assertThat(mediaRepo.findByMediaKey("lab-tour").block().getId()).isEqualTo(second);
  }

  @Test
  void visitorsFindAClearedFileByItsKeyWithItsTitleAndClearedPoster() {
    long video = uploaded(FileSamples.mp4(1_000), "tour.mp4", "video/mp4").get("id").longValue();
    Media image = com.ssasr.cms.testsupport.Fixtures.media("b".repeat(32) + ".png");
    long poster = mediaRepo.save(image).block().getId();
    describe(video, "Lab tour", poster, 200);
    setKey(admin, video, "lab-tour", 200);

    web.get().uri("/api/v1/media/key/lab-tour").exchange().expectStatus().isNotFound(); // not cleared yet
    clear(video);
    JsonNode found = web.get().uri("/api/v1/media/key/lab-tour").exchange().expectStatus().isOk()
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=300")
        .expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(found.get("id").longValue()).isEqualTo(video);
    assertThat(found.get("kind").stringValue()).isEqualTo("VIDEO");
    assertThat(found.get("src").stringValue()).isEqualTo("/api/v1/media/" + video);
    assertThat(found.get("title").stringValue()).isEqualTo("Lab tour");
    assertThat(found.has("poster")).as("the poster is not cleared").isFalse();

    clear(poster);
    JsonNode withPoster = web.get().uri("/api/v1/media/key/lab-tour").exchange().expectStatus().isOk()
        .expectBody(JsonNode.class).returnResult().getResponseBody();
    assertThat(withPoster.get("poster").stringValue()).isEqualTo("/api/v1/media/" + poster);

    web.get().uri("/api/v1/media/key/no-such-key").exchange().expectStatus().isNotFound();
    web.get().uri("/api/v1/media/key/NOT_A_KEY").exchange().expectStatus().isNotFound();
  }
}
