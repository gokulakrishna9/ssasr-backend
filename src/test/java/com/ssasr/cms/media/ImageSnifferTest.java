package com.ssasr.cms.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.testsupport.ImageSamples;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Requirement 8.1: the format is decided by the bytes, and damaged or oversized images are refused. */
class ImageSnifferTest {

  private static ImageSniffer.Result sniff(byte[] data) throws Exception {
    return ImageSniffer.sniff(data);
  }

  // ---- accepted formats ----

  @Test
  void readsJpeg() throws Exception {
    assertThat(sniff(ImageSamples.jpeg(7, 5))).isEqualTo(new ImageSniffer.Result("image/jpeg", "jpg", 7, 5));
  }

  @Test
  void readsPng() throws Exception {
    assertThat(sniff(ImageSamples.png(9, 4))).isEqualTo(new ImageSniffer.Result("image/png", "png", 9, 4));
  }

  @Test
  void readsGif() throws Exception {
    assertThat(sniff(ImageSamples.gif(6, 8))).isEqualTo(new ImageSniffer.Result("image/gif", "gif", 6, 8));
  }

  @Test
  void readsAllThreeWebpKinds() throws Exception {
    assertThat(sniff(ImageSamples.webpLossy(320, 200))).isEqualTo(new ImageSniffer.Result("image/webp", "webp", 320, 200));
    assertThat(sniff(ImageSamples.webpLossless(321, 201))).isEqualTo(new ImageSniffer.Result("image/webp", "webp", 321, 201));
    assertThat(sniff(ImageSamples.webpExtended(1920, 1080))).isEqualTo(new ImageSniffer.Result("image/webp", "webp", 1920, 1080));
  }

  @Test
  void readsOneByOneImages() throws Exception {
    assertThat(sniff(ImageSamples.png(1, 1)).width()).isEqualTo(1);
    assertThat(sniff(ImageSamples.webpLossless(1, 1)).height()).isEqualTo(1);
  }

  // ---- not images ----

  @Test
  void rejectsEmptyAndNull() {
    assertThatThrownBy(() -> sniff(new byte[0])).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(null)).isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  @Test
  void rejectsTextWhateverItIsCalled() {
    assertThatThrownBy(() -> sniff(ImageSamples.text("just some text, named photo.png")))
        .isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  @Test
  void rejectsSvgAndHtml() {
    assertThatThrownBy(() -> sniff(ImageSamples.text("<svg xmlns='http://www.w3.org/2000/svg' onload='alert(1)'/>")))
        .isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(ImageSamples.text("<html><script>alert(1)</script></html>")))
        .isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  @Test
  void rejectsOtherBinaryFormats() {
    assertThatThrownBy(() -> sniff("%PDF-1.7\n%".getBytes())).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(new byte[] {'P', 'K', 3, 4, 0, 0, 0, 0})).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(new byte[] {'B', 'M', 0, 0, 0, 0, 0, 0})).isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  @Test
  void aWaveFileIsNotWebp() {
    byte[] wav = ImageSamples.webpLossy(10, 10);
    wav[8] = 'W';
    wav[9] = 'A';
    wav[10] = 'V';
    wav[11] = 'E';
    assertThatThrownBy(() -> sniff(wav)).isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  @Test
  void rejectsAnImageFollowedByAScriptAsTheOnlyContent() {
    // A JPEG start with no frame header: the size cannot be read.
    byte[] script = ImageSamples.text("<script>alert(1)</script>");
    byte[] polyglot = new byte[3 + script.length];
    polyglot[0] = (byte) 0xFF;
    polyglot[1] = (byte) 0xD8;
    polyglot[2] = (byte) 0xFF;
    System.arraycopy(script, 0, polyglot, 3, script.length);
    assertThatThrownBy(() -> sniff(polyglot)).isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  // ---- damaged files ----

  @Test
  void rejectsFilesWithoutTheirEndMarker() {
    byte[] jpeg = ImageSamples.jpeg(20, 20);
    byte[] png = ImageSamples.png(20, 20);
    byte[] gif = ImageSamples.gif(20, 20);
    byte[] webp = ImageSamples.webpLossless(20, 20);
    assertThatThrownBy(() -> sniff(ImageSamples.head(jpeg, jpeg.length - 2))).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(ImageSamples.head(png, png.length - 1))).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(ImageSamples.head(png, png.length - 12))).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(ImageSamples.head(gif, gif.length - 1))).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(ImageSamples.head(webp, webp.length - 1))).isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"jpeg", "png", "gif", "webpLossy", "webpLossless", "webpExtended"})
  void everyShortenedFileEndsInAnInvalidImageErrorNeverAnotherException(String kind) {
    byte[] full = switch (kind) {
      case "jpeg" -> ImageSamples.jpeg(16, 16);
      case "png" -> ImageSamples.png(16, 16);
      case "gif" -> ImageSamples.gif(16, 16);
      case "webpLossy" -> ImageSamples.webpLossy(16, 16);
      case "webpLossless" -> ImageSamples.webpLossless(16, 16);
      default -> ImageSamples.webpExtended(16, 16);
    };
    for (int length = 0; length < full.length; length++) {
      byte[] cut = Arrays.copyOf(full, length);
      try {
        ImageSniffer.sniff(cut);
      } catch (ImageSniffer.InvalidImageException expected) {
        // the only acceptable failure
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"jpeg", "png", "gif", "webpLossy", "webpLossless", "webpExtended"})
  void aHeaderThatEndsEarlyIsRejected(String kind) {
    byte[] full = switch (kind) {
      case "jpeg" -> ImageSamples.jpeg(16, 16);
      case "png" -> ImageSamples.png(16, 16);
      case "gif" -> ImageSamples.gif(16, 16);
      case "webpLossy" -> ImageSamples.webpLossy(16, 16);
      case "webpLossless" -> ImageSamples.webpLossless(16, 16);
      default -> ImageSamples.webpExtended(16, 16);
    };
    assertThatThrownBy(() -> sniff(ImageSamples.head(full, 12))).isInstanceOf(ImageSniffer.InvalidImageException.class);
    assertThatThrownBy(() -> sniff(ImageSamples.head(full, 4))).isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  // ---- size limits ----

  @Test
  void rejectsZeroWidthOrHeight() {
    assertThatThrownBy(() -> sniff(withSize(ImageSamples.png(2, 2), 0, 5)))
        .isInstanceOf(ImageSniffer.InvalidImageException.class).hasMessageContaining("size");
    assertThatThrownBy(() -> sniff(withSize(ImageSamples.png(2, 2), 5, 0)))
        .isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  @Test
  void acceptsTheLargestSideAndRejectsOneMore() throws Exception {
    assertThat(sniff(withSize(ImageSamples.png(2, 2), 20_000, 5)).width()).isEqualTo(20_000);
    assertThatThrownBy(() -> sniff(withSize(ImageSamples.png(2, 2), 20_001, 5)))
        .isInstanceOf(ImageSniffer.InvalidImageException.class).hasMessageContaining("20000");
  }

  @Test
  void rejectsMoreThanOneHundredMegapixels() throws Exception {
    assertThat(sniff(withSize(ImageSamples.png(2, 2), 10_000, 10_000)).height()).isEqualTo(10_000);
    assertThatThrownBy(() -> sniff(withSize(ImageSamples.png(2, 2), 10_001, 10_000)))
        .isInstanceOf(ImageSniffer.InvalidImageException.class).hasMessageContaining("million");
  }

  @Test
  void aHugeDeclaredPngSizeIsRefusedNotOverflowed() {
    byte[] png = ImageSamples.png(2, 2);
    for (int i = 16; i < 20; i++) {
      png[i] = (byte) 0xFF; // width 4,294,967,295
    }
    assertThatThrownBy(() -> sniff(png)).isInstanceOf(ImageSniffer.InvalidImageException.class);
  }

  /** A PNG with the width and height fields of its header replaced. The checksum is not checked. */
  private static byte[] withSize(byte[] png, int width, int height) {
    byte[] copy = png.clone();
    putBe32(copy, 16, width);
    putBe32(copy, 20, height);
    return copy;
  }

  private static void putBe32(byte[] a, int at, int v) {
    a[at] = (byte) (v >> 24);
    a[at + 1] = (byte) (v >> 16);
    a[at + 2] = (byte) (v >> 8);
    a[at + 3] = (byte) v;
  }
}
