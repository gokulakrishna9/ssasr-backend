package com.ssasr.cms.richtext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;

/** What a Visitor sees of a stored body (Requirements 5.6 and 8.4). */
class PublicBodyAssemblerTest extends MySqlIntegrationTest {

  @Autowired MediaRepository mediaRepository;
  @Autowired PublicBodyAssembler assembler;

  private static Media media(long id, boolean cleared, String alt, String caption, String credit, Integer width, Integer height) {
    Media m = Fixtures.media("file-" + id + ".png");
    m.setId(id);
    m.setCopyrightCleared(cleared);
    m.setAltText(alt);
    m.setCaption(caption);
    m.setCredit(credit);
    m.setWidth(width);
    m.setHeight(height);
    return m;
  }

  private static String paragraphWithImages(int... ids) {
    StringBuilder inline = new StringBuilder("{'type':'text','text':'before '}");
    for (int id : ids) {
      inline.append(",{'type':'image','attrs':{'mediaId':").append(id).append("}}");
    }
    inline.append(",{'type':'text','text':' after'}");
    return "{'type':'doc','content':[{'type':'paragraph','content':[" + inline + "]}]}";
  }

  // ---- the pure part ----

  @Test
  void aClearedImageBecomesAPublicImageWithItsDescription() {
    Map<Long, Media> cleared = Map.of(5L, media(5, true, "Dr. Rao in the lab", "At work", "SSASR", 1200, 800));
    JsonNode result = PublicBodyAssembler.transform(Json.of(paragraphWithImages(5)), cleared);

    JsonNode image = result.get("content").get(0).get("content").get(1);
    assertThat(image.get("type").stringValue()).isEqualTo("image");
    JsonNode attrs = image.get("attrs");
    assertThat(attrs.get("src").stringValue()).isEqualTo("/api/v1/media/5");
    assertThat(attrs.get("alt").stringValue()).isEqualTo("Dr. Rao in the lab");
    assertThat(attrs.get("caption").stringValue()).isEqualTo("At work");
    assertThat(attrs.get("credit").stringValue()).isEqualTo("SSASR");
    assertThat(attrs.get("width").intValue()).isEqualTo(1200);
    assertThat(attrs.get("height").intValue()).isEqualTo(800);
    assertThat(attrs.has("mediaId")).as("the internal id is not part of the public attributes").isFalse();
  }

  @Test
  void emptyDescriptionFieldsAreLeftOut() {
    Map<Long, Media> cleared = Map.of(5L, media(5, true, " ", null, "", null, null));
    JsonNode attrs = PublicBodyAssembler.transform(Json.of(paragraphWithImages(5)), cleared).get("content").get(0).get("content").get(1).get("attrs");
    assertThat(attrs.propertyNames()).containsExactly("src");
  }

  @Test
  void anImageThatIsNotClearedOrNoLongerExistsIsRemoved() {
    // The map holds only cleared media, as the assembler builds it: 6 is uncleared, 7 is gone.
    Map<Long, Media> cleared = Map.of(5L, media(5, true, "ok", null, null, 10, 10));
    JsonNode result = PublicBodyAssembler.transform(Json.of(paragraphWithImages(6, 5, 7)), cleared);

    JsonNode inline = result.get("content").get(0).get("content");
    assertThat(inline).hasSize(3); // before, the one cleared image, after
    assertThat(inline.get(0).get("text").stringValue()).isEqualTo("before ");
    assertThat(inline.get(1).get("attrs").get("src").stringValue()).isEqualTo("/api/v1/media/5");
    assertThat(inline.get(2).get("text").stringValue()).isEqualTo(" after");
  }

  @Test
  void aParagraphThatLosesItsOnlyImageKeepsNoEmptyContent() {
    JsonNode result = PublicBodyAssembler.transform(
        Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'image','attrs':{'mediaId':6}}]}]}"), Map.of());
    assertThat(result.get("content").get(0).has("content")).isFalse();
    assertThat(result.get("content").get(0).get("type").stringValue()).isEqualTo("paragraph");
  }

  @Test
  void everythingElseIsCopiedUnchanged() {
    JsonNode stored = Json.resource("richtext/editor-output.json");
    JsonNode result = PublicBodyAssembler.transform(stored, Map.of());
    // The fixture has one image; without cleared media it disappears and nothing else changes.
    String withoutImage = stored.toString().replaceAll(",\\{\"type\":\"image\",\"attrs\":\\{\"mediaId\":5\\}\\}", "");
    assertThat(result.toString()).isEqualTo(withoutImage);
  }

  @Test
  void theStoredTreeIsNotModified() {
    JsonNode stored = Json.of(paragraphWithImages(5, 6));
    String before = stored.toString();
    PublicBodyAssembler.transform(stored, Map.of(5L, media(5, true, "a", null, null, null, null)));
    assertThat(stored.toString()).isEqualTo(before);
  }

  @Test
  void animageWithAMissingOrBrokenIdIsRemoved() {
    JsonNode result = PublicBodyAssembler.transform(Json.of("{'type':'doc','content':[{'type':'paragraph','content':["
        + "{'type':'image'},{'type':'image','attrs':{}},{'type':'image','attrs':{'mediaId':'5'}},{'type':'image','attrs':{'mediaId':1.5}},"
        + "{'type':'text','text':'kept'}]}]}"), Map.of(5L, media(5, true, null, null, null, null, null)));
    assertThat(result.get("content").get(0).get("content")).hasSize(1);
  }

  // ---- with the database ----

  @Test
  void anAssembledPageUsesTheDatabaseRowsAndTheirCurrentClearance() {
    Media cleared = mediaRepository.save(clearedMedia("c.png", true, "Cleared alt")).block();
    Media uncleared = mediaRepository.save(clearedMedia("u.png", false, "Uncleared alt")).block();

    JsonNode body = Json.of(paragraphWithImages(cleared.getId().intValue(), uncleared.getId().intValue(), 999_999));
    JsonNode result = assembler.assemble(body).block();
    JsonNode inline = result.get("content").get(0).get("content");
    assertThat(inline).hasSize(3);
    assertThat(inline.get(1).get("attrs").get("src").stringValue()).isEqualTo("/api/v1/media/" + cleared.getId());
    assertThat(inline.get(1).get("attrs").get("alt").stringValue()).isEqualTo("Cleared alt");
    assertThat(result.toString()).doesNotContain("Uncleared alt");

    // Clearing the other image changes the output at once: nothing is cached in the assembler.
    uncleared.setCopyrightCleared(true);
    mediaRepository.save(uncleared).block();
    assertThat(assembler.assemble(body).block().get("content").get(0).get("content")).hasSize(4);
  }

  @Test
  void aBodyWithoutImagesDoesNotTouchTheDatabase() {
    MediaRepository repo = mock(MediaRepository.class);
    PublicBodyAssembler plain = new PublicBodyAssembler(repo);
    JsonNode body = Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'x'}]}]}");
    assertThat(plain.assemble(body).block()).isEqualTo(body);
    verify(repo, never()).findByIdIn(anyCollection());
  }

  @Test
  void allSectionsOfAPageAreLoadedWithOneQuery() {
    MediaRepository repo = mock(MediaRepository.class);
    when(repo.findByIdIn(anyCollection())).thenReturn(Flux.just(media(5, true, "five", null, null, null, null), media(6, false, "six", null, null, null, null)));
    PublicBodyAssembler many = new PublicBodyAssembler(repo);

    List<JsonNode> bodies = List.of(Json.of(paragraphWithImages(5)), Json.of(paragraphWithImages(5, 6)), Json.of(paragraphWithImages(7)),
        Json.of("{'type':'doc'}"));
    List<JsonNode> out = many.assembleAll(bodies).block();

    @SuppressWarnings("unchecked")
    ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
    verify(repo, times(1)).findByIdIn(ids.capture());
    assertThat(Set.copyOf(ids.getValue())).containsExactlyInAnyOrder(5L, 6L, 7L);
    assertThat(out).hasSize(4);
    assertThat(out.get(0).get("content").get(0).get("content")).hasSize(3);
    assertThat(out.get(1).get("content").get(0).get("content")).as("6 is not cleared").hasSize(3);
    assertThat(out.get(2).get("content").get(0).get("content")).as("7 does not exist").hasSize(2);
  }

  private static Media clearedMedia(String fileName, boolean cleared, String alt) {
    Media m = Fixtures.media(fileName);
    m.setCopyrightCleared(cleared);
    m.setAltText(alt);
    return m;
  }
}
