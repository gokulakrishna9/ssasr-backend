package com.ssasr.cms.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.testsupport.FileSamples;
import com.ssasr.cms.testsupport.ImageSamples;
import com.ssasr.cms.testsupport.TestProps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

/** Layout spec, Requirements 12.1 to 12.3: formats from the bytes, limits, and no partial file left behind. */
class StreamingUploadTest {
  private static final String STEM = "0123456789abcdef0123456789abcdef";
  private static final int MB = 1024 * 1024;

  @TempDir Path dir;

  private LocalDiskMediaStorage storage() {
    SsasrProperties d = TestProps.defaults();
    return new LocalDiskMediaStorage(new SsasrProperties(d.jwt(), dir.toString(), d.allowedOrigins(), d.claimTerms(), d.login(),
        d.seed(), d.bootstrapAdmin(), d.security(), d.web()));
  }

  /** The bytes in chunks of {@code chunk}, as the network delivers them. */
  private static Flux<DataBuffer> chunks(byte[] bytes, int chunk) {
    return Flux.range(0, (bytes.length + chunk - 1) / chunk)
        .map(i -> DefaultDataBufferFactory.sharedInstance.wrap(Arrays.copyOfRange(bytes, i * chunk, Math.min(bytes.length, (i + 1) * chunk))));
  }

  private List<String> files() throws IOException {
    try (Stream<Path> s = Files.list(dir)) {
      return s.map(p -> p.getFileName().toString()).sorted().toList();
    }
  }

  @Test
  void takesMp4WebmAndPdfFromTheirBytesWhateverTheChunks() throws IOException {
    StreamingUpload upload = new StreamingUpload(storage(), MediaLimits.DEFAULT);
    for (var sample : List.of(FileSamples.mp4(100_000), FileSamples.webm(100_000), FileSamples.pdf(30_000))) {
      for (int chunk : new int[] {1, 7, 64, 8192}) {
        StepVerifier.create(upload.receive(STEM, chunks(sample, chunk), (long) sample.length))
            .assertNext(r -> assertThat(r.size()).isEqualTo(sample.length))
            .verifyComplete();
        assertThat(Files.readAllBytes(dir.resolve(STEM + ".upload"))).isEqualTo(sample);
        Files.delete(dir.resolve(STEM + ".upload"));
      }
    }
    StepVerifier.create(upload.receive(STEM, chunks(FileSamples.webm(500), 3), null))
        .assertNext(r -> assertThat(r.format()).isEqualTo(new FileSniffer.Result(MediaKind.VIDEO, "video/webm", "webm")))
        .verifyComplete();
  }

  @Test
  void refusesOtherFormatsAndLeavesNoFile() throws IOException {
    StreamingUpload upload = new StreamingUpload(storage(), MediaLimits.DEFAULT);
    for (byte[] other : List.of(ImageSamples.png(10, 10), FileSamples.ebml("matroska", 5000), "just text".getBytes(), new byte[200])) {
      StepVerifier.create(upload.receive(STEM, chunks(other, 16), null))
          .expectErrorSatisfies(e -> assertThat(e).isInstanceOf(InvalidRequestException.class)
              .satisfies(x -> assertThat(((InvalidRequestException) x).errors().get(0).field()).isEqualTo("file")))
          .verify();
      assertThat(files()).isEmpty();
    }
    StepVerifier.create(upload.receive(STEM, Flux.empty(), 0L)).expectError(InvalidRequestException.class).verify();
    assertThat(files()).isEmpty();
  }

  @Test
  void stopsAtTheLimitOfTheKindAndRemovesThePartialFile() throws IOException {
    StreamingUpload upload = new StreamingUpload(storage(), new MediaLimits(2, 1));
    AtomicInteger delivered = new AtomicInteger();
    byte[] video = FileSamples.mp4(5 * MB);
    StepVerifier.create(upload.receive(STEM, chunks(video, 64 * 1024).doOnNext(b -> delivered.incrementAndGet()), null))
        .expectErrorSatisfies(e -> {
          assertThat(e).isInstanceOf(ResponseStatusException.class);
          assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
          assertThat(((ResponseStatusException) e).getReason()).isEqualTo("The video is larger than 2 MB.");
        })
        .verify();
    assertThat(delivered.get()).as("reading stops soon after the limit").isLessThan(5 * 16);
    assertThat(files()).isEmpty();

    byte[] pdf = FileSamples.pdf(3 * MB / 2);
    StepVerifier.create(upload.receive(STEM, chunks(pdf, 64 * 1024), null))
        .expectErrorSatisfies(e -> assertThat(((ResponseStatusException) e).getReason()).isEqualTo("The document is larger than 1 MB."))
        .verify();
    assertThat(files()).isEmpty();
  }

  @Test
  void refusesADeclaredLengthOverTheLimitBeforeReading() throws IOException {
    StreamingUpload upload = new StreamingUpload(storage(), new MediaLimits(2, 1));
    AtomicBoolean read = new AtomicBoolean();
    Flux<DataBuffer> body = chunks(FileSamples.mp4(1000), 100).doOnSubscribe(s -> read.set(true));
    StepVerifier.create(upload.receive(STEM, body, 3L * MB)).expectError(ResponseStatusException.class).verify();
    assertThat(read).isFalse();
    // a PDF declared over its own limit is refused once its first bytes show what it is
    StepVerifier.create(upload.receive(STEM, chunks(FileSamples.pdf(1000), 100), (long) (MB + MB / 2)))
        .expectError(ResponseStatusException.class).verify();
    assertThat(files()).isEmpty();
  }

  @Test
  void removesThePartialFileWhenTheConnectionFails() throws IOException {
    StreamingUpload upload = new StreamingUpload(storage(), MediaLimits.DEFAULT);
    Flux<DataBuffer> broken = chunks(FileSamples.mp4(10_000), 1000).take(3).concatWith(Flux.error(new IOException("connection reset")));
    StepVerifier.create(upload.receive(STEM, broken, null)).expectError(IOException.class).verify();
    assertThat(files()).isEmpty();
  }

  @Test
  void keepsTheUploadUnderItsGeneratedNameInOneStep() throws IOException {
    LocalDiskMediaStorage storage = storage();
    StreamingUpload upload = new StreamingUpload(storage, MediaLimits.DEFAULT);
    byte[] video = FileSamples.webm(2000);
    upload.receive(STEM, chunks(video, 500), null).block();
    storage.keepUpload(STEM, STEM + ".webm").block();
    assertThat(files()).containsExactly(STEM + ".webm");
    assertThat(storage.open(STEM + ".webm").block()).isNotNull();
    // an upload file is never a stored file
    assertThat(LocalDiskMediaStorage.FILE_NAME.matcher(STEM + ".upload").matches()).isFalse();
  }
}
