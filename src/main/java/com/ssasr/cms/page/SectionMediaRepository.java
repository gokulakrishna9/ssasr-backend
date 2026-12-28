package com.ssasr.cms.page;

import java.util.Set;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Which media each section uses ({@code section_media}). The table has a composite key, which Spring Data
 * repositories do not support, so this class uses {@link DatabaseClient}. Call {@link #replace} inside the
 * same transaction as the section write.
 */
@Repository
public class SectionMediaRepository {

  private final DatabaseClient db;

  public SectionMediaRepository(DatabaseClient db) {
    this.db = db;
  }

  /** Makes the stored set for the section equal to {@code mediaIds}. */
  public Mono<Void> replace(long sectionId, Set<Long> mediaIds) {
    Mono<Void> delete = db.sql("DELETE FROM section_media WHERE section_id = :section")
        .bind("section", sectionId).then();
    Flux<Void> inserts = Flux.fromIterable(mediaIds).concatMap(mediaId ->
        db.sql("INSERT INTO section_media (section_id, media_id) VALUES (:section, :media)")
            .bind("section", sectionId).bind("media", mediaId).then());
    return delete.thenMany(inserts).then();
  }

  public Flux<Long> mediaIdsOfSection(long sectionId) {
    return db.sql("SELECT media_id FROM section_media WHERE section_id = :section ORDER BY media_id")
        .bind("section", sectionId).map(row -> row.get("media_id", Long.class)).all();
  }

  /** Distinct media used anywhere on a page (all tabs, hidden ones too). Publishing checks their alt text. */
  public Flux<Long> mediaIdsOfPage(long pageId) {
    return db.sql("""
            SELECT DISTINCT sm.media_id FROM section_media sm
            JOIN page_section s ON s.id = sm.section_id
            JOIN page_tab t ON t.id = s.tab_id
            WHERE t.page_id = :page ORDER BY sm.media_id""")
        .bind("page", pageId).map(row -> row.get("media_id", Long.class)).all();
  }

  /** A media record that a section uses must not be deleted. */
  public Mono<Boolean> isUsed(long mediaId) {
    return db.sql("SELECT 1 AS used FROM section_media WHERE media_id = :media LIMIT 1")
        .bind("media", mediaId).map(row -> true).one().defaultIfEmpty(false);
  }

  /** The pages whose output changes when this media is cleared or un-cleared. */
  public Flux<Long> pageIdsUsing(long mediaId) {
    return db.sql("""
            SELECT DISTINCT t.page_id FROM section_media sm
            JOIN page_section s ON s.id = sm.section_id
            JOIN page_tab t ON t.id = s.tab_id
            WHERE sm.media_id = :media ORDER BY t.page_id""")
        .bind("media", mediaId).map(row -> row.get("page_id", Long.class)).all();
  }
}
