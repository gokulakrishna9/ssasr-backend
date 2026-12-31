package com.ssasr.cms.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.auth.Role;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.FileSamples;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirements 13.12 to 13.14: PDF documents in the media library, and how visitors get them. */
class DocumentApiTest extends ApiTest {
  @Autowired MediaRepository mediaRepo;

  private String editor;
  private String admin;

  @BeforeEach
  void signedIn() {
    clock.set(Instant.parse("2030-01-01T00:00:00Z"));
    editor = accessTokenOf(newUser("editor@example.org", Role.EDITOR));
    admin = accessTokenOf(newUser("admin@example.org", Role.ADMIN));
  }

  private long upload(byte[] bytes, String name) {
    return web.post().uri(b -> b.path("/api/v1/admin/media/files").queryParam("name", name).build())
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + editor).contentType(MediaType.APPLICATION_PDF).bodyValue(bytes).exchange()
        .expectStatus().isCreated().expectBody(JsonNode.class).returnResult().getResponseBody().get("id").longValue();
  }

  private void put(String token, String uri, Map<String, ?> body) {
    web.put().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
        .bodyValue(body).exchange().expectStatus().isOk();
  }

  private void titleAndClear(long id, String title) {
    Map<String, Object> describe = new HashMap<>();
    describe.put("version", mediaRepo.findById(id).block().getVersion());
    describe.put("title", title);
    put(editor, "/api/v1/admin/media/" + id, describe);
    put(admin, "/api/v1/admin/media/" + id + "/copyright", Map.of("version", mediaRepo.findById(id).block().getVersion(), "cleared", true));
  }

  @Test
  void aPdfIsADocumentFromItsBytes() {
    long id = upload(FileSamples.pdf(20_000), "Annual report.pdf");
    Media m = mediaRepo.findById(id).block();
    assertThat(m.getKind()).isEqualTo(MediaKind.DOCUMENT);
    assertThat(m.getContentType()).isEqualTo("application/pdf");
    assertThat(m.getFileName()).endsWith(".pdf");
  }

  @Test
  void anUnclearedDocumentIsNotServed() {
    long id = upload(FileSamples.pdf(5_000), "draft.pdf");
    web.get().uri("/api/v1/media/" + id).exchange().expectStatus().isNotFound();
  }

  @Test
  void aClearedDocumentDownloadsInASandboxNamedAfterItsTitleAndAnswersRanges() {
    byte[] bytes = FileSamples.pdf(8_000);
    long id = upload(bytes, "x.pdf");
    titleAndClear(id, "Annual report 2025/26");
    web.get().uri("/api/v1/media/" + id).exchange().expectStatus().isOk()
        .expectHeader().contentType(MediaType.APPLICATION_PDF)
        .expectHeader().valueEquals("Content-Security-Policy", "default-src 'none'; sandbox")
        .expectHeader().valueEquals(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Annual report 2025 26.pdf\"")
        .expectHeader().valueEquals("Accept-Ranges", "bytes");
    byte[] part = web.get().uri("/api/v1/media/" + id).header(HttpHeaders.RANGE, "bytes=0-4").exchange()
        .expectStatus().isEqualTo(206).expectBody(byte[].class).returnResult().getResponseBody();
    assertThat(part).isEqualTo(Arrays.copyOfRange(bytes, 0, 5));
  }

  @Test
  void aDocumentWithoutATitleIsNamedByItsId() {
    Media m = com.ssasr.cms.testsupport.Fixtures.media("e".repeat(32) + ".pdf");
    m.setId(42L);
    m.setKind(MediaKind.DOCUMENT);
    assertThat(PublicMediaController.disposition(m)).isEqualTo("attachment; filename=\"document-42.pdf\"");
    m.setTitle("Rapport annuel \u00e9t\u00e9");
    assertThat(PublicMediaController.disposition(m)).startsWith("attachment; filename=").contains(".pdf");
    m.setKind(MediaKind.VIDEO);
    assertThat(PublicMediaController.disposition(m)).isEqualTo("inline");
  }
}
