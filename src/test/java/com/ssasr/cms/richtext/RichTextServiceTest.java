package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import reactor.test.StepVerifier;
import tools.jackson.databind.JsonNode;

/** Validation of a body on write, with the real database deciding which images exist. */
class RichTextServiceTest extends MySqlIntegrationTest {

  @Autowired MediaRepository mediaRepository;
  @Autowired RichTextService service;

  private static JsonNode doc(String inline) {
    return Json.of("{'type':'doc','content':[{'type':'paragraph','content':[" + inline + "]}]}");
  }

  @Test
  void aBodyWithAnExistingImageIsAcceptedAndReportsTheImage() {
    Media saved = mediaRepository.save(Fixtures.media("exists.png")).block();
    JsonNode body = doc("{'type':'text','text':'x'},{'type':'image','attrs':{'mediaId':" + saved.getId() + "}}");

    RichTextValidator.Valid valid = service.validate(body).block();
    assertThat(valid.mediaIds()).containsExactly(saved.getId());
    assertThat(valid.json()).contains("\"mediaId\":" + saved.getId());
  }

  @Test
  void anImageThatDoesNotExistIsRefusedNamingItsPath() {
    JsonNode body = doc("{'type':'text','text':'x'},{'type':'image','attrs':{'mediaId':987654}}");
    StepVerifier.create(service.validate(body)).expectErrorSatisfies(e -> {
      assertThat(e).isInstanceOf(InvalidRequestException.class);
      var problem = ((InvalidRequestException) e).errors().get(0);
      assertThat(problem.field()).isEqualTo("body/content/0/content/1/attrs/mediaId");
      assertThat(problem.message()).contains("does not exist");
    }).verify();
  }

  @Test
  void aStructuralProblemIsRefusedToo() {
    JsonNode body = Json.of("{'type':'doc','content':[{'type':'codeBlock'}]}");
    StepVerifier.create(service.validate(body)).expectErrorSatisfies(e ->
        assertThat(((InvalidRequestException) e).errors().get(0).field()).isEqualTo("body/content/0/type")).verify();
  }

  @Test
  void aNullBodyIsRefused() {
    StepVerifier.create(service.validate(null)).expectErrorSatisfies(e ->
        assertThat(((InvalidRequestException) e).errors().get(0).field()).isEqualTo("body")).verify();
  }

  @Test
  void theStoredFormIsCanonical() {
    JsonNode body = Json.of("{'type':'doc','content':[{'type':'paragraph','attrs':{},'content':[{'type':'text','text':'x','marks':[]}]}]}");
    assertThat(service.validate(body).block().json())
        .isEqualTo("{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"x\"}]}]}");
  }

  @Test
  void aBodyWithoutImagesDoesNotQueryTheDatabase() {
    MediaRepository repo = mock(MediaRepository.class);
    RichTextService plain = new RichTextService(repo);
    assertThat(plain.validate(doc("{'type':'text','text':'x'}")).block()).isNotNull();
    verify(repo, never()).findByIdIn(anyCollection());
  }

  @Test
  void aDatabaseFailureIsNotMistakenForAnInvalidBody() {
    MediaRepository repo = mock(MediaRepository.class);
    org.mockito.Mockito.when(repo.findByIdIn(anyCollection())).thenReturn(reactor.core.publisher.Flux.error(new IllegalStateException("db down")));
    RichTextService failing = new RichTextService(repo);
    StepVerifier.create(failing.validate(doc("{'type':'image','attrs':{'mediaId':5}}")))
        .expectErrorMatches(e -> e instanceof IllegalStateException && !(e instanceof InvalidRequestException)).verify();
  }
}
