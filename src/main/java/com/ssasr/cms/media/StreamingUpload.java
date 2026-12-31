package com.ssasr.cms.media;

import com.ssasr.cms.common.error.InvalidRequestException;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Receives a video or PDF document as a raw request body (layout spec, Requirements 12.1 to 12.3). The body goes to
 * disk as it arrives; it is never held in memory. The first {@value FileSniffer#HEAD_BYTES} bytes decide the format,
 * and with it the limit; the upload stops as soon as it passes the limit. A declared length over the limit is refused
 * before anything is read. On any failure the partial file is removed.
 */
@Component
public class StreamingUpload {
  static final String NOT_A_FORMAT = "must be an MP4 or WebM video or a PDF document (images use the image upload)";

  /** What arrived: its format and size. The file is the upload file of the stem, not yet kept. */
  public record Received(FileSniffer.Result format, long size) {}

  private final MediaStorage storage;
  private final MediaLimits limits;

  public StreamingUpload(MediaStorage storage, MediaLimits limits) {
    this.storage = storage;
    this.limits = limits;
  }

  /** The state of one upload: the leading bytes, the format once known, and the count. */
  private final class Progress {
    final byte[] head = new byte[FileSniffer.HEAD_BYTES];
    final Long declared;
    int headLength;
    FileSniffer.Result format;
    long count;

    Progress(Long declared) {
      this.declared = declared;
    }

    void take(DataBuffer buffer) {
      int n = buffer.readableByteCount();
      if (format == null) {
        int copy = Math.min(head.length - headLength, n);
        for (int i = 0; i < copy; i++) {
          head[headLength + i] = buffer.getByte(buffer.readPosition() + i);
        }
        headLength += copy;
        if (headLength == head.length) {
          decide();
        }
      }
      count += n;
      long limit = format == null ? limits.largest() : limits.maxBytes(format.kind());
      if (count > limit) {
        throw tooLarge(format == null ? MediaKind.VIDEO : format.kind());
      }
    }

    void decide() {
      format = FileSniffer.sniff(head, headLength).orElseThrow(() -> InvalidRequestException.of("file", NOT_A_FORMAT));
      if (declared != null && declared > limits.maxBytes(format.kind())) {
        throw tooLarge(format.kind());
      }
    }
  }

  /**
   * @param stem          the upload file's name: 32 hex characters
   * @param declaredBytes the request's {@code Content-Length}, when it has one
   */
  public Mono<Received> receive(String stem, Flux<DataBuffer> body, Long declaredBytes) {
    return Mono.defer(() -> {
      if (declaredBytes != null && declaredBytes > limits.largest()) {
        return Mono.error(tooLarge(limits.videoMaxMb() >= limits.documentMaxMb() ? MediaKind.VIDEO : MediaKind.DOCUMENT));
      }
      Progress progress = new Progress(declaredBytes);
      Flux<DataBuffer> checked = body.handle((buffer, sink) -> {
        try {
          progress.take(buffer);
          sink.next(buffer);
        } catch (RuntimeException e) {
          DataBufferUtils.release(buffer);
          sink.error(e);
        }
      });
      return storage.writeUpload(stem, checked)
          .then(Mono.fromCallable(() -> {
            if (progress.count == 0) {
              throw InvalidRequestException.of("file", "is empty");
            }
            if (progress.format == null) {
              progress.decide(); // a file shorter than the head
            }
            return new Received(progress.format, progress.count);
          }))
          .onErrorResume(e -> storage.discardUpload(stem).onErrorResume(x -> Mono.empty()).then(Mono.error(e)));
    });
  }

  private ResponseStatusException tooLarge(MediaKind kind) {
    String what = kind == MediaKind.DOCUMENT ? "The document" : "The video";
    return new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, what + " is larger than " + limits.megabytes(kind) + " MB.");
  }
}
