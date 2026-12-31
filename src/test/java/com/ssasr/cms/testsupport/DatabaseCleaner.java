package com.ssasr.cms.testsupport;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Empties every application table between tests (not {@code flyway_schema_history}). Deletes in
 * dependency order, so it does not need to switch foreign-key checks off for the session.
 */
@Component
public class DatabaseCleaner {

  private final DatabaseClient db;

  public DatabaseCleaner(DatabaseClient db) {
    this.db = db;
  }

  public Mono<Void> clean() {
    return Mono.defer(() -> run("DELETE FROM audit_log")
        .then(run("DELETE FROM section_media"))
        .then(run("DELETE FROM page_section"))
        .then(run("DELETE FROM page_tab"))
        .then(run("UPDATE page SET parent_id = NULL"))
        .then(run("DELETE FROM page"))
        .then(run("DELETE FROM media"))
        .then(run("DELETE FROM site_chrome"))
        .then(run("DELETE FROM refresh_token"))
        .then(run("DELETE FROM app_user")));
  }

  private Mono<Void> run(String sql) {
    return db.sql(sql).then();
  }
}
