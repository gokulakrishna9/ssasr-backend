package com.ssasr.cms.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.page.PageRepository;
import com.ssasr.cms.page.SectionMediaRepository;
import com.ssasr.cms.testsupport.ImageSamples;
import com.ssasr.cms.testsupport.TestProps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Requirement 8.1: a file whose database record could not be written does not stay on the disk. */
class MediaServiceFailureTest {
  @TempDir Path dir;

  @Test
  void theFileIsRemovedWhenTheDatabaseInsertFails() throws Exception {
    SsasrProperties d = TestProps.defaults();
    LocalDiskMediaStorage storage = new LocalDiskMediaStorage(new SsasrProperties(d.jwt(), dir.toString(), d.allowedOrigins(),
        d.claimTerms(), d.login(), d.seed(), d.bootstrapAdmin(), d.security(), d.web()));
    MediaRepository repository = mock(MediaRepository.class);
    when(repository.save(any(Media.class))).thenReturn(Mono.error(new IllegalStateException("database is down")));
    MediaService service = new MediaService(repository, mock(MediaSearchRepository.class), mock(SectionMediaRepository.class),
        mock(PageRepository.class), storage, new StreamingUpload(storage, MediaLimits.DEFAULT), mock(AuditService.class), mock(TransactionalOperator.class),
        Clock.fixed(Instant.parse("2030-01-01T00:00:00Z"), ZoneOffset.UTC));

    byte[] png = ImageSamples.png(4, 4);
    Flux<org.springframework.core.io.buffer.DataBuffer> content = Flux.just(DefaultDataBufferFactory.sharedInstance.wrap(png));

    assertThatThrownBy(() -> service.upload(content, "a.png", 1L).block()).hasMessageContaining("database is down");
    try (Stream<Path> files = Files.list(dir)) {
      assertThat(files.toList()).isEmpty();
    }
  }

  @Test
  void displayNamesLoseDirectoriesAndControlCharacters() {
    assertThat(MediaService.displayName("../../a.png")).isEqualTo("a.png");
    assertThat(MediaService.displayName("C:\\x\\y.png")).isEqualTo("y.png");
    assertThat(MediaService.displayName("a\u0000b\n.png")).isEqualTo("ab.png");
    assertThat(MediaService.displayName("   ")).isNull();
    assertThat(MediaService.displayName(null)).isNull();
    assertThat(MediaService.displayName("x".repeat(400))).hasSize(255);
    assertThat(MediaService.displayName("dir/")).isNull();
  }
}
