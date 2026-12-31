package com.ssasr.cms.chrome;

import com.ssasr.cms.audit.AuditActions;
import com.ssasr.cms.audit.AuditService;
import com.ssasr.cms.auth.CurrentUser;
import com.ssasr.cms.auth.Role;
import com.ssasr.cms.common.error.FieldProblem;
import com.ssasr.cms.common.error.InvalidRequestException;
import com.ssasr.cms.common.error.Versions;
import com.ssasr.cms.common.time.Times;
import com.ssasr.cms.component.ComponentValidator;
import com.ssasr.cms.component.PublicComponentAssembler;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.media.MediaKind;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.richtext.ClaimScanner;
import com.ssasr.cms.richtext.ClaimWarning;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The header and footer (layout spec, Requirement 15): the draft an Editor saves, the published copy Visitors get,
 * and the checks between them. The rows are created when first needed: the draft from the published copy, or empty.
 */
@Service
public class SiteChromeService {
  /** The stored content is small; this stops a huge request before it is walked. */
  public static final int MAX_BYTES = 64 * 1024;

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final String[] PARTS = {SiteChromeSchema.HEADER, SiteChromeSchema.FOOTER};

  /** The published content as Visitors get it, with its {@code ETag}. */
  public record Public(JsonNode content, String etag) {}

  private final SiteChromeRepository rows;
  private final MediaRepository media;
  private final ClaimScanner claims;
  private final AuditService audit;
  private final TransactionalOperator tx;
  private final Clock clock;

  public SiteChromeService(SiteChromeRepository rows, MediaRepository media, ClaimScanner claims, AuditService audit,
      TransactionalOperator tx, Clock clock) {
    this.rows = rows;
    this.media = media;
    this.claims = claims;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
  }

  // ---- admin ----

  public Mono<SiteChromeView> draft() {
    return draftRow().zipWith(publishedRow()).map(t -> view(t.getT1(), t.getT2()));
  }

  public Mono<SiteChromeView> save(SaveSiteChromeRequest request, CurrentUser user) {
    return validate(request.content()).flatMap(valid -> draftRow().zipWith(publishedRow()).flatMap(t -> {
      SiteChrome draft = t.getT1();
      Versions.require(draft.getVersion(), request.version());
      // An EDITOR may remove an item added since the last publish; a published one only an ADMIN (Requirement 15.6).
      Set<String> removed = extraIds(parse(draft.getContent()));
      removed.retainAll(extraIds(parse(t.getT2().getContent())));
      removed.removeAll(extraIds(valid.config()));
      if (!removed.isEmpty() && user.role() != Role.ADMIN) {
        return Mono.<SiteChromeView>error(new AccessDeniedException("Only an admin can delete published items"));
      }
      draft.setContent(valid.json());
      draft.setUpdatedAt(Times.now(clock));
      draft.setUpdatedBy(user.id());
      return rows.save(draft)
          .flatMap(saved -> audit.record(user.id(), AuditActions.UPDATE, AuditActions.SITE_CHROME, null,
              "draft: " + summary(valid.config()) + (removed.isEmpty() ? "" : "; removed " + String.join(", ", removed)))
              .thenReturn(view(saved, t.getT2())));
    }));
  }

  /** Copies the draft to the published row, with the checks of a Page (Requirement 15.7). EDITOR or ADMIN. */
  public Mono<SiteChromeView> publish(PublishSiteChromeRequest request, long actorId) {
    boolean acknowledged = Boolean.TRUE.equals(request.acknowledgeClaims());
    return draftRow().flatMap(draft -> {
      Versions.require(draft.getVersion(), request.version());
      JsonNode content = parse(draft.getContent());
      List<ClaimWarning> warnings = claimWarnings(content);
      return requireShowableImages(content).then(Mono.defer(() -> {
        if (!warnings.isEmpty() && !acknowledged) {
          return Mono.<SiteChromeView>error(InvalidRequestException.of("acknowledgeClaims",
              "The header or footer contains claim terms (" + terms(warnings)
                  + "). Review them, then publish again with acknowledgeClaims set to true."));
        }
        LocalDateTime now = Times.now(clock);
        Mono<SiteChrome> copy = rows.findById(SiteChrome.PUBLISHED)
            .defaultIfEmpty(SiteChrome.of(SiteChrome.PUBLISHED, SiteChromeSchema.EMPTY, now, actorId))
            .flatMap(published -> {
              published.setContent(draft.getContent());
              published.setUpdatedAt(now);
              published.setUpdatedBy(actorId);
              return rows.save(published);
            });
        return tx.transactional(copy.flatMap(published -> audit.record(actorId, AuditActions.PUBLISH,
                AuditActions.SITE_CHROME, null, summary(content) + (warnings.isEmpty() ? "" : "; claims: " + terms(warnings)))
            .thenReturn(view(draft, published))));
      }));
    });
  }

  // ---- public ----

  /**
   * The published content without hidden parts, images Visitors may not see, or the {@code visible} flags. Before
   * the first publish both parts are empty, and the website shows today's header and footer (Requirement 15.9).
   */
  public Mono<Public> published() {
    return rows.findById(SiteChrome.PUBLISHED).map(SiteChrome::getContent).defaultIfEmpty(SiteChromeSchema.EMPTY)
        .flatMap(json -> {
          JsonNode stored = parse(json);
          Set<Long> ids = ComponentValidator.referencedMediaIds(SiteChromeSchema.INSTANCE, stored);
          Mono<Map<Long, Media>> cleared = ids.isEmpty()
              ? Mono.just(Map.of())
              : media.findByIdIn(ids).filter(Media::isCopyrightCleared).filter(m -> m.getKind() == MediaKind.IMAGE)
                  .collect(Collectors.toMap(Media::getId, Function.identity()));
          return cleared.map(map -> {
            JsonNode assembled = PublicComponentAssembler.transform(SiteChromeSchema.INSTANCE, stored, map);
            JsonNode shown = forVisitors(assembled == null ? parse(SiteChromeSchema.EMPTY) : assembled);
            return new Public(shown, etag(MAPPER.writeValueAsString(shown)));
          });
        });
  }

  // ---- rows ----

  private Mono<SiteChrome> publishedRow() {
    return rows.findById(SiteChrome.PUBLISHED)
        .defaultIfEmpty(SiteChrome.of(SiteChrome.PUBLISHED, SiteChromeSchema.EMPTY, null, null));
  }

  /** The draft row; on first use a copy of the published content (or empty). Two first uses at once both read it. */
  private Mono<SiteChrome> draftRow() {
    return rows.findById(SiteChrome.DRAFT).switchIfEmpty(Mono.defer(() -> publishedRow().flatMap(published ->
        rows.save(SiteChrome.of(SiteChrome.DRAFT, published.getContent(), Times.now(clock), null))
            .onErrorResume(DataIntegrityViolationException.class, e -> rows.findById(SiteChrome.DRAFT)))));
  }

  private SiteChromeView view(SiteChrome draft, SiteChrome published) {
    JsonNode content = parse(draft.getContent());
    boolean changed = !content.equals(parse(published.getContent()));
    return new SiteChromeView(draft.getVersion(), content, changed, draft.getUpdatedAt(), published.getUpdatedAt(),
        List.copyOf(extraIds(parse(published.getContent()))), claimWarnings(content));
  }

  // ---- checks ----

  private Mono<ComponentValidator.Valid> validate(JsonNode content) {
    return Mono.defer(() -> {
      if (MAPPER.writeValueAsBytes(content).length > MAX_BYTES) {
        throw InvalidRequestException.of("content", "must be at most 64 KB");
      }
      Set<Long> referenced = ComponentValidator.referencedMediaIds(SiteChromeSchema.INSTANCE, content);
      Mono<Map<Long, MediaKind>> existing = referenced.isEmpty()
          ? Mono.just(Map.of())
          : media.findByIdIn(referenced).collectMap(Media::getId, Media::getKind);
      return existing.map(kinds -> switch (ComponentValidator.validate(SiteChromeSchema.INSTANCE, content, kinds)) {
        case ComponentValidator.Valid valid -> valid;
        case ComponentValidator.Invalid invalid -> throw InvalidRequestException.of(
            invalid.path().isEmpty() ? "content" : "content." + invalid.path(), invalid.message());
      });
    });
  }

  /** Every image Visitors would see needs to exist, be cleared and have alt text (Requirement 15.7). */
  private Mono<Void> requireShowableImages(JsonNode content) {
    Map<String, Long> shown = shownImages(content);
    if (shown.isEmpty()) {
      return Mono.empty();
    }
    return media.findByIdIn(Set.copyOf(shown.values())).collectMap(Media::getId, Function.identity()).flatMap(found -> {
      List<FieldProblem> problems = new ArrayList<>();
      shown.forEach((path, id) -> {
        Media m = found.get(id);
        if (m == null) {
          problems.add(new FieldProblem(path, "Image " + id + " does not exist"));
        } else if (!m.isCopyrightCleared()) {
          problems.add(new FieldProblem(path, "Image " + id + " is not cleared for copyright"));
        } else if (m.getAltText() == null || m.getAltText().isBlank()) {
          problems.add(new FieldProblem(path, "Image " + id + " has no alt text"));
        }
      });
      return problems.isEmpty() ? Mono.<Void>empty() : Mono.<Void>error(new InvalidRequestException(problems));
    });
  }

  /** The images of the shown Logos and image items, by the path of their field. */
  private static Map<String, Long> shownImages(JsonNode content) {
    Map<String, Long> out = new java.util.LinkedHashMap<>();
    for (String part : PARTS) {
      JsonNode p = content.path(part);
      JsonNode logo = p.get("logo");
      if (logo != null && logo.path("visible").booleanValue()) {
        out.put(part + ".logo.image", logo.get("image").longValue());
      }
      JsonNode extras = p.path("extras");
      for (int i = 0; i < extras.size(); i++) {
        JsonNode item = extras.get(i);
        if (item.path("visible").booleanValue() && item.has("image")) {
          out.put(part + ".extras[" + i + "].image", item.get("image").longValue());
        }
      }
    }
    return out;
  }

  /** The claim terms in the texts Visitors would read: the shown Titles and text items (Requirement 15.6). */
  List<ClaimWarning> claimWarnings(JsonNode content) {
    List<ClaimWarning> found = new ArrayList<>();
    for (String part : PARTS) {
      JsonNode p = content.path(part);
      JsonNode title = p.get("title");
      if (title != null && title.path("visible").booleanValue()) {
        found.addAll(claims.scan(part + ".title.text", null, title.path("text").stringValue()));
      }
      JsonNode extras = p.path("extras");
      for (int i = 0; i < extras.size(); i++) {
        JsonNode item = extras.get(i);
        if (item.path("visible").booleanValue() && item.has("text")) {
          found.addAll(claims.scan(part + ".extras[" + i + "].text", null, item.get("text").stringValue()));
        }
      }
    }
    return found;
  }

  // ---- shaping ----

  /** Leaves out what is hidden, and a Logo whose image may not be shown; drops the {@code visible} flags. */
  static JsonNode forVisitors(JsonNode assembled) {
    ObjectNode out = MAPPER.createObjectNode();
    for (String part : PARTS) {
      JsonNode p = assembled.path(part);
      ObjectNode shown = out.putObject(part);
      JsonNode logo = p.get("logo");
      if (logo != null && logo.path("visible").booleanValue() && logo.path("image").isObject()) {
        ObjectNode l = shown.putObject("logo");
        l.set("image", logo.get("image"));
        l.set("height", logo.get("height"));
      }
      JsonNode title = p.get("title");
      if (title != null && title.path("visible").booleanValue()) {
        shown.putObject("title").set("text", title.get("text"));
      }
      ArrayNode extras = shown.putArray("extras");
      p.path("extras").forEach(item -> {
        if (item.path("visible").booleanValue()) {
          ObjectNode copy = ((ObjectNode) item).deepCopy();
          copy.remove("visible");
          extras.add(copy);
        }
      });
    }
    return out;
  }

  private static Set<String> extraIds(JsonNode content) {
    Set<String> ids = new LinkedHashSet<>();
    for (String part : PARTS) {
      content.path(part).path("extras").forEach(item -> ids.add(part + "/" + item.path("id").stringValue()));
    }
    return ids;
  }

  /** For the audit row: what each part holds, never the texts. */
  private static String summary(JsonNode content) {
    List<String> parts = new ArrayList<>();
    for (String part : PARTS) {
      JsonNode p = content.path(part);
      List<String> has = new ArrayList<>();
      if (p.has("logo")) {
        has.add("logo" + (p.get("logo").path("visible").booleanValue() ? "" : " (hidden)"));
      }
      if (p.has("title")) {
        has.add("title" + (p.get("title").path("visible").booleanValue() ? "" : " (hidden)"));
      }
      has.add(p.path("extras").size() + " extra items");
      parts.add(part + " " + String.join(", ", has));
    }
    return String.join("; ", parts);
  }

  private static String terms(List<ClaimWarning> warnings) {
    return warnings.stream().map(w -> w.term() + " (" + w.field() + ")").collect(Collectors.joining(", "));
  }

  private static JsonNode parse(String json) {
    return MAPPER.readTree(json);
  }

  static String etag(String json) {
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
      return "\"" + HexFormat.of().formatHex(hash, 0, 12) + "\"";
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
