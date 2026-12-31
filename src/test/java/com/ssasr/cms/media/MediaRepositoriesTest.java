package com.ssasr.cms.media;

import static com.ssasr.cms.testsupport.Fixtures.T0;
import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.test.StepVerifier;

class MediaRepositoriesTest extends MySqlIntegrationTest {

  @Autowired MediaRepository media;
  @Autowired MediaSearchRepository search;

  private Media save(String fileName, boolean cleared, String alt, String original, int minutesAfterT0) {
    Media m = Fixtures.media(fileName);
    m.setCopyrightCleared(cleared);
    m.setAltText(alt);
    m.setOriginalName(original);
    m.setCreatedAt(T0.plusMinutes(minutesAfterT0));
    return media.save(m).block();
  }

  @Test
  void aMediaRecordRoundTripsAndStartsUncleared() {
    Media saved = media.save(Fixtures.media("round.png")).block();
    Media read = media.findById(saved.getId()).block();
    assertThat(read.getFileName()).isEqualTo("round.png");
    assertThat(read.isCopyrightCleared()).isFalse();
    assertThat(read.getWidth()).isEqualTo(100);
    assertThat(read.getAltText()).isNull();
    assertThat(read.getVersion()).isZero();
    assertThat(media.findByFileName("round.png").block().getId()).isEqualTo(saved.getId());
    assertThat(media.findByFileName("other.png").block()).isNull();
  }

  @Test
  void clearingBumpsTheVersionAndAStaleChangeIsRejected() {
    Media saved = media.save(Fixtures.media("lock.png")).block();
    Media a = media.findById(saved.getId()).block();
    Media b = media.findById(saved.getId()).block();
    a.setCopyrightCleared(true);
    assertThat(media.save(a).block().getVersion()).isEqualTo(1L);
    b.setAltText("stale");
    StepVerifier.create(media.save(b)).expectError(OptimisticLockingFailureException.class).verify();
    assertThat(media.findById(saved.getId()).block().isCopyrightCleared()).isTrue();
  }

  @Test
  void aSectionBodyLookupFindsSeveralImagesInOneQuery() {
    Media a = save("a.png", true, "alt a", "a.png", 1);
    Media b = save("b.png", false, "alt b", "b.png", 2);
    save("c.png", true, "alt c", "c.png", 3);
    assertThat(media.findByIdIn(List.of(a.getId(), b.getId(), 999_999L)).map(Media::getFileName).collectList().block())
        .containsExactlyInAnyOrder("a.png", "b.png");
  }

  @Test
  void libraryListsNewestFirstAndFiltersByCopyrightStatus() {
    save("old.png", true, "old", "old.png", 1);
    save("mid.png", false, "mid", "mid.png", 2);
    save("new.png", false, "new", "new.png", 3);

    var all = search.search(null, null, null, PageParams.of(0, 10)).block();
    assertThat(all.items()).extracting(Media::getFileName).containsExactly("new.png", "mid.png", "old.png");
    assertThat(all.totalElements()).isEqualTo(3);

    var uncleared = search.search(false, null, null, PageParams.of(0, 10)).block();
    assertThat(uncleared.items()).extracting(Media::getFileName).containsExactly("new.png", "mid.png");
    var cleared = search.search(true, null, null, PageParams.of(0, 10)).block();
    assertThat(cleared.items()).extracting(Media::getFileName).containsExactly("old.png");
  }

  @Test
  void libraryTextSearchMatchesNameAltTextAndCaptionAndEscapesWildcards() {
    save("1.png", false, "Dr. Rao in the laboratory", "IMG_0001.jpg", 1);
    Media captioned = Fixtures.media("2.png");
    captioned.setCaption("The polyhouse at dawn");
    captioned.setCreatedAt(T0.plusMinutes(2));
    media.save(captioned).block();
    save("3.png", false, "100% cotton", "scan_3.jpg", 3);
    save("4.png", false, "100X cotton", "scan-4.jpg", 4);

    PageParams p = PageParams.of(0, 10);
    assertThat(search.search(null, null, "laboratory", p).block().items()).extracting(Media::getFileName).containsExactly("1.png");
    assertThat(search.search(null, null, "polyhouse", p).block().items()).extracting(Media::getFileName).containsExactly("2.png");
    assertThat(search.search(null, null, "IMG_0001", p).block().items()).extracting(Media::getFileName).containsExactly("1.png");
    assertThat(search.search(null, null, "100%", p).block().items()).as("percent is a plain character").extracting(Media::getFileName).containsExactly("3.png");
    assertThat(search.search(null, null, "scan_3", p).block().items()).as("underscore is a plain character").extracting(Media::getFileName).containsExactly("3.png");
    assertThat(search.search(false, null, "cotton", p).block().totalElements()).isEqualTo(2);
  }

  @Test
  void libraryPagingReturnsTheRightSlice() {
    for (int i = 1; i <= 12; i++) {
      save("p%02d.png".formatted(i), false, "x", "p%02d.png".formatted(i), i);
    }
    var second = search.search(null, null, null, PageParams.of(1, 5)).block();
    assertThat(second.items()).extracting(Media::getFileName).containsExactly("p07.png", "p06.png", "p05.png", "p04.png", "p03.png");
    assertThat(second.totalElements()).isEqualTo(12);
  }
}
