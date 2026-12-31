package com.ssasr.cms.db;

import static com.ssasr.cms.testsupport.Fixtures.T0;
import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.auth.AppUserRepository;
import com.ssasr.cms.auth.RefreshToken;
import com.ssasr.cms.auth.RefreshTokenRepository;
import com.ssasr.cms.media.MediaRepository;
import com.ssasr.cms.page.Page;
import com.ssasr.cms.page.PageRepository;
import com.ssasr.cms.page.PageSectionRepository;
import com.ssasr.cms.page.PageTab;
import com.ssasr.cms.page.PageTabRepository;
import com.ssasr.cms.page.SectionMediaRepository;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** The schema created by the Flyway migrations: structure, keys, cascades and checks (Requirement 2). */
class SchemaTest extends MySqlIntegrationTest {

  private static final Set<String> TABLES = Set.of(
      "app_user", "refresh_token", "page", "page_tab", "page_section", "media", "section_media", "audit_log",
      "site_chrome"); // the header and footer (layout spec, V10)

  @Autowired DatabaseClient db;
  @Autowired AppUserRepository users;
  @Autowired RefreshTokenRepository refreshTokens;
  @Autowired PageRepository pages;
  @Autowired PageTabRepository tabs;
  @Autowired PageSectionRepository sections;
  @Autowired MediaRepository media;
  @Autowired SectionMediaRepository sectionMedia;

  private long count(String table) {
    return db.sql("SELECT COUNT(*) AS n FROM " + table).map(r -> r.get("n", Long.class)).one().block();
  }

  // ---- structure ----

  @Test
  void flywayAppliedEveryMigrationInOrderAndAllSucceeded() {
    List<String> rows = db.sql("SELECT version, success FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank")
        .map(r -> r.get("version", String.class) + ":" + r.get("success", Boolean.class))
        .all().collectList().block();
    assertThat(rows).containsExactly("1:true", "2:true", "3:true", "4:true", "5:true", "6:true", "7:true", "8:true", "9:true", "10:true");
  }

  @Test
  void exactlyTheExpectedTablesExist() {
    List<String> names = db.sql("SELECT table_name AS name FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'")
        .map(r -> r.get("name", String.class)).all().collectList().block();
    assertThat(names).containsExactlyInAnyOrderElementsOf(TABLES);
  }

  @Test
  void everyTableIsInnoDbWithUtf8mb4() {
    List<String> bad = db.sql("""
            SELECT table_name AS name FROM information_schema.tables
            WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'
              AND (engine <> 'InnoDB' OR table_collation <> 'utf8mb4_0900_ai_ci')""")
        .map(r -> r.get("name", String.class)).all().collectList().block();
    assertThat(bad).isEmpty();
  }

  @Test
  void everyDatetimeColumnHasMillisecondPrecisionAndNoTimestampColumnsExist() {
    List<String> wrongPrecision = db.sql("""
            SELECT CONCAT(table_name, '.', column_name) AS col FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'
              AND data_type = 'datetime' AND datetime_precision <> 3""")
        .map(r -> r.get("col", String.class)).all().collectList().block();
    assertThat(wrongPrecision).isEmpty();

    long timestamps = db.sql("""
            SELECT COUNT(*) AS n FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history' AND data_type = 'timestamp'""")
        .map(r -> r.get("n", Long.class)).one().block();
    assertThat(timestamps).as("TIMESTAMP columns depend on the server time zone").isZero();

    long datetimes = db.sql("""
            SELECT COUNT(*) AS n FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history' AND data_type = 'datetime'""")
        .map(r -> r.get("n", Long.class)).one().block();
    assertThat(datetimes).isGreaterThan(10);
  }

  @Test
  void everyForeignKeyIsDeclared() {
    List<String> fks = db.sql("SELECT constraint_name AS name FROM information_schema.table_constraints WHERE table_schema = DATABASE() AND constraint_type = 'FOREIGN KEY'")
        .map(r -> r.get("name", String.class)).all().collectList().block();
    assertThat(fks).containsExactlyInAnyOrder(
        "fk_refresh_user", "fk_page_parent", "fk_page_user", "fk_tab_page", "fk_section_tab", "fk_sm_section", "fk_sm_media",
        "fk_media_poster", // a video's poster (layout spec, V9)
        "fk_chrome_user"); // the header and footer (layout spec, V10)
  }

  @Test
  void indexesForTheApiFiltersExist() {
    List<String> indexes = db.sql("SELECT DISTINCT index_name AS name FROM information_schema.statistics WHERE table_schema = DATABASE()")
        .map(r -> r.get("name", String.class)).all().collectList().block();
    assertThat(indexes).contains("ix_page_state", "ix_page_parent", "ix_tab_page", "ix_section_tab", "uk_page_path", "uk_tab_slug", "uk_user_email",
        "uk_media_key");
  }

  // ---- unique keys ----

  @Test
  void userEmailIsUniqueIgnoringCase() {
    users.save(Fixtures.user("Editor@Example.org")).block();
    StepVerifier.create(users.save(Fixtures.user("editor@example.org")))
        .expectError(DuplicateKeyException.class).verify();
  }

  @Test
  void pagePathIsUnique() {
    pages.save(Fixtures.page("/about")).block();
    StepVerifier.create(pages.save(Fixtures.page("/about"))).expectError(DuplicateKeyException.class).verify();
  }

  @Test
  void tabSlugIsUniqueWithinAPageButNotAcrossPages() {
    Page a = pages.save(Fixtures.page("/a")).block();
    Page b = pages.save(Fixtures.page("/b")).block();
    tabs.save(Fixtures.tab(a.getId(), "main")).block();
    StepVerifier.create(tabs.save(Fixtures.tab(a.getId(), "main"))).expectError(DuplicateKeyException.class).verify();
    StepVerifier.create(tabs.save(Fixtures.tab(b.getId(), "main"))).expectNextCount(1).verifyComplete();
  }

  @Test
  void mediaFileNameIsUnique() {
    media.save(Fixtures.media("abc.png")).block();
    StepVerifier.create(media.save(Fixtures.media("abc.png"))).expectError(DuplicateKeyException.class).verify();
  }

  @Test
  void refreshTokenHashIsUnique() {
    long userId = users.save(Fixtures.user("a@example.org")).block().getId();
    refreshTokens.save(token(userId, "h".repeat(64))).block();
    StepVerifier.create(refreshTokens.save(token(userId, "h".repeat(64)))).expectError(DuplicateKeyException.class).verify();
  }

  // ---- foreign keys and cascades ----

  @Test
  void deletingAPageDeletesItsTabsSectionsAndSectionMediaLinks() {
    Page p = pages.save(Fixtures.page("/cascade")).block();
    PageTab t = tabs.save(Fixtures.tab(p.getId(), "main")).block();
    var s = sections.save(Fixtures.section(t.getId(), 10)).block();
    var m = media.save(Fixtures.media("c1.png")).block();
    sectionMedia.replace(s.getId(), Set.of(m.getId())).block();

    pages.deleteById(p.getId()).block();

    assertThat(count("page_tab")).isZero();
    assertThat(count("page_section")).isZero();
    assertThat(count("section_media")).isZero();
    assertThat(count("media")).as("the image itself stays").isEqualTo(1);
  }

  @Test
  void deletingATabDeletesItsSectionsButNotTheOtherTabs() {
    Page p = pages.save(Fixtures.page("/tabs")).block();
    PageTab keep = tabs.save(Fixtures.tab(p.getId(), "keep")).block();
    PageTab drop = tabs.save(Fixtures.tab(p.getId(), "drop")).block();
    sections.save(Fixtures.section(keep.getId(), 10)).block();
    sections.save(Fixtures.section(drop.getId(), 10)).block();

    tabs.deleteById(drop.getId()).block();

    assertThat(count("page_tab")).isEqualTo(1);
    assertThat(count("page_section")).isEqualTo(1);
  }

  @Test
  void deletingAUserDeletesTheirRefreshTokens() {
    long userId = users.save(Fixtures.user("gone@example.org")).block().getId();
    refreshTokens.save(token(userId, "a".repeat(64))).block();
    users.deleteById(userId).block();
    assertThat(count("refresh_token")).isZero();
  }

  @Test
  void aMediaRecordUsedByASectionCannotBeDeleted() {
    Page p = pages.save(Fixtures.page("/used")).block();
    PageTab t = tabs.save(Fixtures.tab(p.getId(), "main")).block();
    var s = sections.save(Fixtures.section(t.getId(), 10)).block();
    var m = media.save(Fixtures.media("used.png")).block();
    sectionMedia.replace(s.getId(), Set.of(m.getId())).block();

    StepVerifier.create(media.deleteById(m.getId())).expectError(DataIntegrityViolationException.class).verify();
    assertThat(count("media")).isEqualTo(1);
  }

  @Test
  void aPageWithMenuChildrenCannotBeDeleted() {
    Page parent = pages.save(Fixtures.page("/parent")).block();
    Page child = Fixtures.page("/parent/child");
    child.setParentId(parent.getId());
    pages.save(child).block();

    StepVerifier.create(pages.deleteById(parent.getId())).expectError(DataIntegrityViolationException.class).verify();
  }

  @Test
  void rowsCannotPointAtMissingParents() {
    StepVerifier.create(tabs.save(Fixtures.tab(999_999L, "orphan"))).expectError(DataIntegrityViolationException.class).verify();
    StepVerifier.create(sections.save(Fixtures.section(999_999L, 10))).expectError(DataIntegrityViolationException.class).verify();
    Page p = Fixtures.page("/bad-parent");
    p.setParentId(999_999L);
    StepVerifier.create(pages.save(p)).expectError(DataIntegrityViolationException.class).verify();
    Page q = Fixtures.page("/bad-user");
    q.setUpdatedBy(999_999L);
    StepVerifier.create(pages.save(q)).expectError(DataIntegrityViolationException.class).verify();
  }

  // ---- checks and enums ----

  @Test
  void aSectionBodyMustBeValidJson() {
    Page p = pages.save(Fixtures.page("/json")).block();
    PageTab t = tabs.save(Fixtures.tab(p.getId(), "main")).block();

    var bad = Fixtures.section(t.getId(), 10);
    bad.setBody("{not json");
    Mono<?> save = sections.save(bad);
    StepVerifier.create(save).expectErrorSatisfies(e -> {
      assertThat(e).isInstanceOf(DataAccessException.class);
      // Documents what the error handler relies on: a failed CHECK is not a data-integrity (409) error.
      assertThat(e).isNotInstanceOf(DataIntegrityViolationException.class);
    }).verify();

    var good = Fixtures.section(t.getId(), 20);
    good.setBody(Fixtures.doc("Tr\u00e8s bien \u0c24\u0c46\u0c32\u0c41\u0c17\u0c41 \uD83D\uDE00"));
    StepVerifier.create(sections.save(good)).expectNextCount(1).verifyComplete();
    assertThat(count("page_section")).isEqualTo(1);
  }

  @Test
  void aTwoHundredKilobyteBodyIsStoredIntact() {
    Page p = pages.save(Fixtures.page("/big")).block();
    PageTab t = tabs.save(Fixtures.tab(p.getId(), "main")).block();
    var s = Fixtures.section(t.getId(), 10);
    s.setBody(Fixtures.doc("a".repeat(200 * 1024)));
    var saved = sections.save(s).block();
    assertThat(sections.findById(saved.getId()).block().getBody()).isEqualTo(s.getBody());
  }

  @Test
  void enumColumnsRejectUnknownValues() {
    for (String sql : List.of(
        "INSERT INTO page (site, path, title, menu_label, state, created_at, updated_at) VALUES ('MAIN', '/x', 't', 'm', 'NOPE', NOW(3), NOW(3))",
        "INSERT INTO page (site, path, kind, title, menu_label, created_at, updated_at) VALUES ('MAIN', '/y', 'OTHER', 't', 'm', NOW(3), NOW(3))",
        "INSERT INTO page (site, path, title, menu_label, created_at, updated_at) VALUES ('ELSEWHERE', '/z', 't', 'm', NOW(3), NOW(3))",
        "INSERT INTO app_user (email, password_hash, display_name, role, created_at) VALUES ('r@example.org', 'h', 'n', 'OWNER', NOW(3))")) {
      StepVerifier.create(db.sql(sql).then()).expectError(DataAccessException.class).verify();
    }
  }

  @Test
  void defaultsApply() {
    db.sql("INSERT INTO page (site, path, title, menu_label, created_at, updated_at) VALUES ('MAIN', '/defaults', 't', 'm', NOW(3), NOW(3))").then().block();
    Page p = pages.findByPath("/defaults").block();
    assertThat(p.getKind().name()).isEqualTo("CONTENT");
    assertThat(p.getState().name()).isEqualTo("DRAFT");
    assertThat(p.isShowInMenu()).isTrue();
    assertThat(p.getSortOrder()).isZero();
    assertThat(p.getVersion()).isZero();
  }

  @Test
  void timestampsKeepMilliseconds() {
    Page saved = pages.save(Fixtures.page("/time")).block();
    assertThat(pages.findById(saved.getId()).block().getCreatedAt()).isEqualTo(T0);
  }

  private static RefreshToken token(long userId, String hash) {
    RefreshToken t = new RefreshToken();
    t.setUserId(userId);
    t.setTokenHash(hash);
    t.setExpiresAt(T0.plusDays(7));
    t.setCreatedAt(T0);
    return t;
  }
}
