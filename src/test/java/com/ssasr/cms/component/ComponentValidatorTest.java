package com.ssasr.cms.component;

import com.ssasr.cms.media.MediaKind;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.media.Media;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Layout spec, Requirements 11.2 to 11.6 and 11.13: the schema walk, the registry and the public form. */
class ComponentValidatorTest {
  private static final CarouselComponent CAROUSEL = new CarouselComponent();
  private static final Map<Long, MediaKind> IMAGES = Map.of(1L, MediaKind.IMAGE, 2L, MediaKind.IMAGE, 9L, MediaKind.DOCUMENT);

  private static ComponentValidator.Result check(String json) {
    return ComponentValidator.validate(CAROUSEL, Json.of(json), IMAGES);
  }

  private static ComponentValidator.Invalid invalid(String json) {
    ComponentValidator.Result result = check(json);
    assertThat(result).as(json).isInstanceOf(ComponentValidator.Invalid.class);
    return (ComponentValidator.Invalid) result;
  }

  @Test
  void acceptsACarouselAndStoresItNormalised() {
    var valid = (ComponentValidator.Valid) check(
        "{'slides':[{'caption':'  The lab  ','image':1},{'image':2,'link':' /biophoton/about '}],'autoplay':true,'preset':'HERO','intervalSeconds':5}");
    // schema order, trimmed text and links
    assertThat(valid.json()).isEqualTo(
        "{\"preset\":\"HERO\",\"autoplay\":true,\"intervalSeconds\":5,\"slides\":[{\"image\":1,\"caption\":\"The lab\"},{\"image\":2,\"link\":\"/biophoton/about\"}]}");
    assertThat(valid.mediaIds()).containsExactlyInAnyOrder(1L, 2L);
    assertThat(valid.visibleTexts()).containsExactly("The lab");
  }

  @Test
  void leavesOutOptionalFieldsThatAreNullOrEmptyText() {
    var valid = (ComponentValidator.Valid) check("{'preset':'CARDS','autoplay':false,'slides':[{'image':1,'caption':'  ','link':null},{'image':2,'link':''}]}");
    assertThat(valid.json()).isEqualTo("{\"preset\":\"CARDS\",\"autoplay\":false,\"slides\":[{\"image\":1},{\"image\":2}]}");
    assertThat(invalid("{'preset':' ','autoplay':false,'slides':[{'image':1}]}")).extracting(ComponentValidator.Invalid::path, ComponentValidator.Invalid::message)
        .containsExactly("preset", "is required");
  }

  @Test
  void namesThePathOfTheFirstWrongField() {
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[{'image':1},{'image':2,'caption':7}]}").path()).isEqualTo("slides[1].caption");
    assertThat(invalid("{'preset':'SPIN','autoplay':true,'slides':[{'image':1}]}")).extracting(ComponentValidator.Invalid::path, ComponentValidator.Invalid::message)
        .containsExactly("preset", "must be one of HERO, GALLERY, CARDS, THUMBNAILS");
    assertThat(invalid("{'preset':'HERO','slides':[{'image':1}]}").path()).isEqualTo("autoplay");
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[{'image':1,'extra':1}]}").path()).isEqualTo("slides[0].extra");
    assertThat(invalid("{'preset':'HERO','autoplay':true,'colour':'red','slides':[{'image':1}]}").path()).isEqualTo("colour");
    assertThat(invalid("{'preset':'HERO','autoplay':true,'intervalSeconds':2,'slides':[{'image':1}]}").path()).isEqualTo("intervalSeconds");
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[]}").message()).isEqualTo("must have 1 to 20 items");
    assertThat(invalid("[1,2]").path()).isEmpty();
  }

  @Test
  void refusesMediaThatIsMissingOrNotAnImage() {
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[{'image':5}]}").message()).isEqualTo("names a media file that does not exist");
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[{'image':9}]}").message()).isEqualTo("must be an image");
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[{'image':-1}]}").message()).isEqualTo("must be the id of a media file");
  }

  @Test
  void refusesUnsafeLinksAndControlCharacters() {
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[{'image':1,'link':'javascript:alert(1)'}]}").path()).isEqualTo("slides[0].link");
    assertThat(invalid("{'preset':'HERO','autoplay':true,'slides':[{'image':1,'caption':'a\\u0007b'}]}").message()).isEqualTo("must not contain control characters");
    assertThat(check("{'preset':'HERO','autoplay':true,'slides':[{'image':1,'caption':'two\\nlines'}]}")).isInstanceOf(ComponentValidator.Valid.class);
  }

  @Test
  void refusesAnIntervalWithoutAutoplay() {
    assertThat(invalid("{'preset':'CARDS','autoplay':false,'intervalSeconds':5,'slides':[{'image':1}]}"))
        .extracting(ComponentValidator.Invalid::path, ComponentValidator.Invalid::message)
        .containsExactly("intervalSeconds", "is only used when autoplay is on");
  }

  @Test
  void findsReferencedMediaAndVisibleTextWithoutValidating() {
    JsonNode messy = Json.of("{'slides':[{'image':4,'caption':'Seen'},{'image':'x'},'oops',{'image':6}],'preset':3}");
    assertThat(ComponentValidator.referencedMediaIds(CAROUSEL, messy)).containsExactlyInAnyOrder(4L, 6L);
    assertThat(ComponentValidator.visibleTexts(CAROUSEL, messy)).containsExactly("Seen");
  }

  @Test
  void theRegistryRefusesTwoTypesWithOneNameAndBadNames() {
    assertThatThrownBy(() -> new ComponentRegistry(List.of(CAROUSEL, new CarouselComponent())))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("Two component types are named CAROUSEL");
    ComponentType lower = new ComponentType() {
      @Override
      public String name() {
        return "carousel";
      }

      @Override
      public ConfigSchema.ObjectSpec schema() {
        return ConfigSchema.object();
      }
    };
    assertThatThrownBy(() -> new ComponentRegistry(List.of(lower))).isInstanceOf(IllegalStateException.class);
    ComponentRegistry registry = new ComponentRegistry(List.of(CAROUSEL));
    assertThat(registry.names()).containsExactly("CAROUSEL");
    assertThat(registry.find("CAROUSEL")).containsSame(CAROUSEL);
    assertThat(registry.find("CHART")).isEmpty();
    assertThat(registry.find(null)).isEmpty();
  }

  @Test
  void theSchemaFactoriesRefuseNonsense() {
    assertThatThrownBy(() -> ConfigSchema.object(ConfigSchema.required("a", ConfigSchema.bool()), ConfigSchema.optional("a", ConfigSchema.bool())))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ConfigSchema.list(ConfigSchema.bool(), 3, 2)).isInstanceOf(IllegalArgumentException.class);
  }

  // ---- public form ----

  private static Media cleared(long id, String alt) {
    Media m = Fixtures.media("f" + id + ".png");
    m.setId(id);
    m.setAltText(alt);
    m.setCopyrightCleared(true);
    return m;
  }

  @Test
  void thePublicFormHasClearedImagesAndLeavesOutSlidesWhoseImageMayNotBeShown() {
    JsonNode stored = Json.of("{'preset':'GALLERY','autoplay':false,'slides':[{'image':1,'caption':'One'},{'image':2,'caption':'Two'},{'image':3}]}");
    JsonNode out = PublicComponentAssembler.transform(CAROUSEL, stored, Map.of(1L, cleared(1, "The lab")));
    assertThat(out.get("slides")).hasSize(1);
    assertThat(out.get("slides").get(0).get("caption").stringValue()).isEqualTo("One");
    JsonNode image = out.get("slides").get(0).get("image");
    assertThat(image.get("id").longValue()).isEqualTo(1);
    assertThat(image.get("kind").stringValue()).isEqualTo("IMAGE");
    assertThat(image.get("src").stringValue()).isEqualTo("/api/v1/media/1");
    assertThat(image.get("alt").stringValue()).isEqualTo("The lab");
    assertThat(image.get("width").intValue()).isEqualTo(100);
    assertThat(stored.get("slides")).hasSize(3); // the stored tree is not changed
  }

  @Test
  void aNullMediaFieldStaysAsNullForTheMissingFileNotice() {
    ComponentType poster = new ComponentType() {
      @Override
      public String name() {
        return "POSTER";
      }

      @Override
      public ConfigSchema.ObjectSpec schema() {
        return ConfigSchema.object(ConfigSchema.required("picture", ConfigSchema.media(MediaKind.IMAGE, ConfigSchema.OnMissing.NULL)),
            ConfigSchema.optional("title", ConfigSchema.text(50)));
      }
    };
    JsonNode out = PublicComponentAssembler.transform(poster, Json.of("{'picture':7,'title':'T'}"), Map.of());
    assertThat(out.get("picture").isNull()).isTrue();
    assertThat(out.get("title").stringValue()).isEqualTo("T");
  }

  @Test
  void aComponentWhoseOnlyImageIsDroppedAtTheTopIsLeftOut() {
    ComponentType single = new ComponentType() {
      @Override
      public String name() {
        return "SINGLE";
      }

      @Override
      public ConfigSchema.ObjectSpec schema() {
        return ConfigSchema.object(ConfigSchema.required("picture", ConfigSchema.media(MediaKind.IMAGE, ConfigSchema.OnMissing.DROP_ITEM)));
      }
    };
    assertThat(PublicComponentAssembler.transform(single, Json.of("{'picture':7}"), Map.of())).isNull();
  }
}
