package com.ssasr.cms.media;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.common.error.ConflictException;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.error.NotFoundException;
import com.ssasr.cms.common.error.Versions;
import com.ssasr.cms.common.paging.PageParams;
import com.ssasr.cms.common.paging.PageResponse;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.page.PageRepository;
import com.ssasr.cms.page.SectionMediaRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Upload, describe, clear for publication, and delete images (Requirement 8), videos and documents (layout spec,
 * Requirements 12 and 13).
 *
 * <p>Visitors see an image only after an ADMIN has cleared its copyright. Clearing, and a change of alt text,
 * change what the pages that use the image show, so those pages get a new {@code updated_at}.
 */
@Service
public class MediaService {
  public static final int MAX_BYTES = 5 * 1024 * 1024;
  /** The public address of a cleared file. */
  public static final String PUBLIC_URL = "/api/v1/media/";
  private static final SecureRandom RANDOM = new SecureRandom();

  private final MediaRepository media;
  private final MediaSearchRepository search;
  private final SectionMediaRepository usage;
  private final PageRepository pages;
  private final MediaStorage storage;
  private final StreamingUpload streaming;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;

  public MediaService(MediaRepository media, MediaSearchRepository search, SectionMediaRepository usage,
      PageRepository pages, MediaStorage storage, StreamingUpload streaming, AuditService audit, TransactionalOperator tx,
      Clock clock) {
    this.media = media;
    this.search = search;
    this.usage = usage;
    this.pages = pages;
    this.storage = storage;
    this.streaming = streaming;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
  }

  /** A stored image: the record and its file. */
  public record StoredImage(Media media, Resource file) {}

  // ---- upload ----

  /**
   * Reads at most {@value #MAX_BYTES} bytes, checks them by content, stores the file under a generated name,
   * and records it as not cleared. The client's file name is kept for display only.
   */
  public Mono<MediaResponse> upload(Flux<DataBuffer> content, String clientName, long actorId) {
    return DataBufferUtils.join(content, MAX_BYTES + 1)
        .map(MediaService::bytesOf)
        .onErrorMap(DataBufferLimitException.class, e -> tooLarge())
        .defaultIfEmpty(new byte[0])
        .flatMap(bytes -> {
          if (bytes.length > MAX_BYTES) {
            return Mono.error(tooLarge());
          }
          ImageSniffer.Result sniffed;
          try {
            sniffed = ImageSniffer.sniff(bytes);
          } catch (ImageSniffer.InvalidImageException e) {
            return Mono.error(InvalidRequestException.of("file", e.getMessage()));
          }
          String fileName = randomName() + "." + sniffed.extension();
          Media row = new Media();
          row.setFileName(fileName);
          row.setOriginalName(displayName(clientName));
          row.setContentType(sniffed.contentType());
          row.setSizeBytes(bytes.length);
          row.setWidth(sniffed.width());
          row.setHeight(sniffed.height());
          row.setCopyrightCleared(false);
          row.setCreatedAt(Times.now(clock));
          row.setCreatedBy(actorId);
          return storage.save(fileName, bytes)
              .then(Mono.defer(() -> media.save(row)))
              // the file must not outlive a failed insert
              .onErrorResume(e -> storage.delete(fileName).onErrorResume(x -> Mono.empty()).then(Mono.error(e)))
              .flatMap(saved -> audit.record(actorId, AuditActions.CREATE, AuditActions.MEDIA, saved.getId(),
                      "%s %dx%d %d bytes".formatted(saved.getContentType(), saved.getWidth(), saved.getHeight(), saved.getSizeBytes()))
                  .thenReturn(saved));
        })
        .map(MediaResponse::of);
  }

  /**
   * A video or PDF document, streamed to disk (layout spec, Requirements 12.1 to 12.3): the format comes from the
   * bytes, the file gets a generated name, and the record starts as not cleared and without a title.
   */
  public Mono<MediaResponse> uploadFile(Flux<DataBuffer> body, Long declaredBytes, String clientName, long actorId) {
    String stem = randomName();
    return streaming.receive(stem, body, declaredBytes).flatMap(received -> {
      String fileName = stem + "." + received.format().extension();
      Media row = new Media();
      row.setFileName(fileName);
      row.setOriginalName(displayName(clientName));
      row.setContentType(received.format().contentType());
      row.setKind(received.format().kind());
      row.setSizeBytes(received.size());
      row.setCopyrightCleared(false);
      row.setCreatedAt(Times.now(clock));
      row.setCreatedBy(actorId);
      return storage.keepUpload(stem, fileName)
          .then(Mono.defer(() -> media.save(row)))
          .onErrorResume(e -> storage.delete(fileName).onErrorResume(x -> Mono.empty()).then(Mono.error(e)))
          .flatMap(saved -> audit.record(actorId, AuditActions.CREATE, AuditActions.MEDIA, saved.getId(),
              "%s %d bytes".formatted(saved.getContentType(), saved.getSizeBytes())).thenReturn(saved));
    }).map(MediaResponse::of);
  }

  private static ResponseStatusException tooLarge() {
    return new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The image is larger than 5 MB.");
  }

  private static byte[] bytesOf(DataBuffer buffer) {
    try {
      byte[] bytes = new byte[buffer.readableByteCount()];
      buffer.read(bytes);
      return bytes;
    } finally {
      DataBufferUtils.release(buffer);
    }
  }

  private static String randomName() {
    byte[] bytes = new byte[16];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /** The client's name without directories or control characters, at most 255 characters. For display only. */
  static String displayName(String clientName) {
    if (clientName == null) {
      return null;
    }
    String name = clientName.substring(Math.max(clientName.lastIndexOf('/'), clientName.lastIndexOf('\\')) + 1);
    name = name.replaceAll("\\p{Cntrl}", "").strip();
    if (name.length() > 255) {
      name = name.substring(0, 255);
    }
    return name.isEmpty() ? null : name;
  }

  // ---- read ----

  public Mono<PageResponse<MediaResponse>> list(Boolean cleared, MediaKind kind, String q, PageParams params) {
    return search.search(cleared, kind, q, params).map(page -> page.map(MediaResponse::of));
  }

  public Mono<MediaResponse> get(long id) {
    return find(id).map(MediaResponse::of);
  }

  /** The image and its file for a signed-in user, cleared or not. */
  public Mono<StoredImage> openForAdmin(long id) {
    return find(id).flatMap(this::withFile);
  }

  /** The image and its file for a visitor: only when cleared. Anything else is "not found". */
  public Mono<StoredImage> openForPublic(long id) {
    return find(id).filter(Media::isCopyrightCleared)
        .switchIfEmpty(Mono.error(new NotFoundException("Image not found.")))
        .flatMap(this::withFile);
  }

  private Mono<StoredImage> withFile(Media m) {
    return storage.open(m.getFileName())
        .map(file -> new StoredImage(m, file))
        .switchIfEmpty(Mono.error(new NotFoundException("Image not found.")));
  }

  private Mono<Media> find(long id) {
    return media.findById(id).switchIfEmpty(Mono.error(new NotFoundException("Image not found.")));
  }

  // ---- change ----

  public Mono<MediaResponse> update(long id, UpdateMediaRequest request, long actorId) {
    return find(id).flatMap(m -> {
      Versions.require(m.getVersion(), request.version());
      return checkPoster(m, request.posterMediaId()).then(Mono.defer(() -> {
        List<String> changed = new ArrayList<>();
        // what pages show of the file: their cache tags move with it
        boolean shown = change(changed, "altText", m.getAltText(), clean(request.altText()), m::setAltText);
        change(changed, "caption", m.getCaption(), clean(request.caption()), m::setCaption);
        change(changed, "credit", m.getCredit(), clean(request.credit()), m::setCredit);
        change(changed, "copyrightNote", m.getCopyrightNote(), clean(request.copyrightNote()), m::setCopyrightNote);
        shown |= change(changed, "title", m.getTitle(), clean(request.title()), m::setTitle);
        change(changed, "description", m.getDescription(), clean(request.description()), m::setDescription);
        if (!Objects.equals(m.getPosterMediaId(), request.posterMediaId())) {
          m.setPosterMediaId(request.posterMediaId());
          changed.add("poster");
          shown = true;
        }
        if (changed.isEmpty()) {
          return Mono.just(m);
        }
        boolean touch = shown;
        return tx.transactional(Mono.defer(() -> media.save(m)
                .flatMap(saved -> (touch ? touchPagesUsing(saved.getId()) : Mono.<Void>empty()).thenReturn(saved))))
            .flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.MEDIA, saved.getId(),
                "changed " + String.join(", ", changed)).thenReturn(saved));
      }));
    }).map(MediaResponse::of);
  }

  /** A poster is an image of the library, for a video only (layout spec, Requirement 12.4). */
  private Mono<Void> checkPoster(Media m, Long posterId) {
    if (posterId == null || Objects.equals(posterId, m.getPosterMediaId())) {
      return Mono.empty();
    }
    if (m.getKind() != MediaKind.VIDEO) {
      return Mono.error(InvalidRequestException.of("posterMediaId", "only a video has a poster"));
    }
    return media.findById(posterId)
        .filter(p -> p.getKind() == MediaKind.IMAGE)
        .switchIfEmpty(Mono.error(InvalidRequestException.of("posterMediaId", "must be an image of the media library")))
        .then();
  }

  /**
   * ADMIN only (the controller checks). Gives the file a unique key that built-in pages look it up by (layout spec,
   * Requirement 12.8), or removes it with null. A key another file has is a 409.
   */
  public Mono<MediaResponse> setKey(long id, MediaKeyRequest request, long actorId) {
    String key = request.key() == null || request.key().isBlank() ? null : request.key().strip();
    return find(id).flatMap(m -> {
      Versions.require(m.getVersion(), request.version());
      if (Objects.equals(m.getMediaKey(), key)) {
        return Mono.just(m);
      }
      Mono<Void> free = key == null ? Mono.empty() : media.findByMediaKey(key)
          .filter(other -> !other.getId().equals(id))
          .flatMap(other -> Mono.<Void>error(keyTaken()))
          .then();
      return free.then(Mono.defer(() -> {
        m.setMediaKey(key);
        return media.save(m);
      }))
          .onErrorMap(DataIntegrityViolationException.class, e -> keyTaken())
          .flatMap(saved -> audit.record(actorId, AuditActions.UPDATE, AuditActions.MEDIA, saved.getId(),
              key == null ? "key removed" : "key " + key).thenReturn(saved));
    }).map(MediaResponse::of);
  }

  private static ConflictException keyTaken() {
    return new ConflictException("Another file already has this key.");
  }

  /** The cleared file with this key, with its cleared poster when it has one; empty otherwise (Requirement 12.8). */
  public Mono<PublicMediaByKey> findPublicByKey(String key) {
    return media.findByMediaKey(key)
        .filter(Media::isCopyrightCleared)
        .flatMap(m -> {
          Mono<String> poster = m.getPosterMediaId() == null
              ? Mono.empty()
              : media.findById(m.getPosterMediaId()).filter(Media::isCopyrightCleared).map(p -> PUBLIC_URL + p.getId());
          return poster.map(java.util.Optional::of).defaultIfEmpty(java.util.Optional.empty())
              .map(p -> new PublicMediaByKey(m.getId(), m.getKind(), PUBLIC_URL + m.getId(), m.getTitle(), p.orElse(null)));
        });
  }

  /** ADMIN only (the controller checks). Clears or withdraws the image for visitors. */
  public Mono<MediaResponse> setCopyright(long id, CopyrightRequest request, long actorId) {
    return find(id).flatMap(m -> {
      Versions.require(m.getVersion(), request.version());
      m.setCopyrightCleared(request.cleared());
      m.setCopyrightNote(clean(request.note()));
      return tx.transactional(Mono.defer(() -> media.save(m)
              .flatMap(saved -> touchPagesUsing(saved.getId()).thenReturn(saved))))
          .flatMap(saved -> audit.record(actorId, AuditActions.COPYRIGHT, AuditActions.MEDIA, saved.getId(),
              saved.isCopyrightCleared() ? "cleared" : "withdrawn").thenReturn(saved));
    }).map(MediaResponse::of);
  }

  /** ADMIN only (the controller checks). Refused while any section uses the image. */
  public Mono<Void> delete(long id, long actorId) {
    return find(id).flatMap(m -> usage.isUsed(id).flatMap(used -> {
      if (used) {
        return Mono.<Void>error(new ConflictException("The image is used in a section. Remove it there first."));
      }
      // the row first: when that fails nothing is lost; a file left behind is harmless and never served
      return media.delete(m)
          .then(storage.delete(m.getFileName()))
          .then(audit.record(actorId, AuditActions.DELETE, AuditActions.MEDIA, id, m.getContentType()));
    }));
  }

  private Mono<Void> touchPagesUsing(long mediaId) {
    return usage.pageIdsUsing(mediaId).collectList().flatMap(ids ->
        ids.isEmpty() ? Mono.<Void>empty() : pages.touchAll(ids, Times.now(clock)).then());
  }

  private static String clean(String text) {
    if (text == null) {
      return null;
    }
    String trimmed = text.strip();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static boolean change(List<String> changed, String field, String before, String after,
      java.util.function.Consumer<String> setter) {
    if (Objects.equals(before, after)) {
      return false;
    }
    setter.accept(after);
    changed.add(field);
    return true;
  }
}
