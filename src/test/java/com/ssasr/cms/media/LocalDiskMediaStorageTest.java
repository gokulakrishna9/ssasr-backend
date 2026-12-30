package com.ssasr.cms.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.testsupport.TestProps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Requirement 8.1, 8.2: files are stored only under generated names, inside the image directory. */
class LocalDiskMediaStorageTest {
  private static final String NAME = "0123456789abcdef0123456789abcdef.png";

  @TempDir Path dir;

  private LocalDiskMediaStorage storage(Path root) {
    SsasrProperties defaults = TestProps.defaults();
    return new LocalDiskMediaStorage(new SsasrProperties(defaults.jwt(), root.toString(), defaults.allowedOrigins(),
        defaults.claimTerms(), defaults.login(), defaults.seed(), defaults.bootstrapAdmin(), defaults.security(), defaults.web()));
  }

  @Test
  void createsTheDirectory() {
    Path root = dir.resolve("a").resolve("b");
    storage(root);
    assertThat(root).isDirectory();
  }

  @Test
  void savesAndOpens() throws Exception {
    LocalDiskMediaStorage storage = storage(dir);
    storage.save(NAME, new byte[] {1, 2, 3}).block();
    assertThat(Files.readAllBytes(dir.resolve(NAME))).containsExactly(1, 2, 3);
    assertThat(storage.open(NAME).block().contentLength()).isEqualTo(3);
    assertThat(names()).containsExactly(NAME); // no .part file left
  }

  @Test
  void openingAMissingFileGivesNothing() {
    assertThat(storage(dir).open(NAME).block()).isNull();
  }

  @Test
  void doesNotOverwriteAnExistingFile() throws Exception {
    LocalDiskMediaStorage storage = storage(dir);
    storage.save(NAME, new byte[] {1}).block();
    assertThatThrownBy(() -> storage.save(NAME, new byte[] {2}).block()).isInstanceOf(Exception.class);
    assertThat(Files.readAllBytes(dir.resolve(NAME))).containsExactly(1);
    assertThat(names()).containsExactly(NAME);
  }

  @Test
  void deleteRemovesTheFileAndIsHarmlessWhenItIsGone() {
    LocalDiskMediaStorage storage = storage(dir);
    storage.save(NAME, new byte[] {1}).block();
    storage.delete(NAME).block();
    storage.delete(NAME).block();
    assertThat(names()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "../0123456789abcdef0123456789abcdef.png",
      "..\\0123456789abcdef0123456789abcdef.png",
      "sub/0123456789abcdef0123456789abcdef.png",
      "/etc/passwd",
      "C:\\Windows\\win.ini",
      "photo.png",
      "0123456789abcdef0123456789abcdef.svg",
      "0123456789abcdef0123456789abcdef.png.exe",
      "0123456789ABCDEF0123456789ABCDEF.png",
      "0123456789abcdef.png",
      "0123456789abcdef0123456789abcdef.png\u0000.txt",
      ""})
  void refusesNamesThatAreNotGenerated(String name) {
    LocalDiskMediaStorage storage = storage(dir);
    assertThatThrownBy(() -> storage.save(name, new byte[] {1}).block()).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> storage.open(name).block()).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> storage.delete(name).block()).isInstanceOf(IllegalArgumentException.class);
    assertThat(names()).isEmpty();
  }

  private List<String> names() {
    try (Stream<Path> files = Files.list(dir)) {
      return files.map(p -> p.getFileName().toString()).toList();
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
