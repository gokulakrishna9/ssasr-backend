package com.ssasr.cms.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.page.Page;
import com.ssasr.cms.page.PageRepository;
import com.ssasr.cms.page.PageSectionRepository;
import com.ssasr.cms.page.PageTabRepository;
import com.ssasr.cms.testsupport.ApiTest;
import com.ssasr.cms.testsupport.Fixtures;
import com.ssasr.cms.testsupport.Json;
import com.ssasr.cms.testsupport.TestProps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * Feature: ssasr-backend, Property 11: running the seed any number of times, on any starting state of existing
 * pages, leaves existing pages unchanged and creates only the missing ones (Requirement 3.5). The starting states are
 * random subsets of a small seed (a tree with a GROUP and a LINK) in which some pages were changed by an "Editor".
 * The random source is seeded per round and the seed is part of the failure message, so a failing round can be replayed.
 */
class SeedIdempotenceTest extends ApiTest {
  @Autowired SeedService seed;
  @Autowired PageRepository pageRepo;
  @Autowired PageTabRepository tabRepo;
  @Autowired PageSectionRepository sectionRepo;

  private static final int PAGES = 12;

  private static JsonNode body(String text) {
    return Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'text','text':'" + text + "'}]}]}");
  }

  /** Pages p1..p12. p1 is a root GROUP, p2 and p3 are below it, the rest are below earlier pages; p12 is a LINK. */
  private static SeedModel smallSeed() {
    List<SeedModel.SeedPage> pages = new ArrayList<>();
    for (int i = 1; i <= PAGES; i++) {
      boolean link = i == PAGES;
      boolean group = i == 1;
      String parent = i == 1 ? null : i <= 3 ? "/p1" : "/p" + (2 + (i % 2));
      List<SeedModel.SeedTab> tabs = (link || group) ? List.of()
          : List.of(new SeedModel.SeedTab("main", "Main", false, List.of(
              new SeedModel.SeedSection("TOP", 10, "Heading " + i, true, body("First " + i)),
              new SeedModel.SeedSection("TOP", 20, null, true, body("Second " + i)))));
      pages.add(new SeedModel.SeedPage(link ? null : "/p" + i, link ? "LINK" : group ? "GROUP" : "CONTENT", "MAIN", parent,
          "Title " + i, "Label " + i, i * 10, true, link ? "/p2" : null, "Description " + i, tabs));
    }
    return new SeedModel(pages, List.of());
  }

  private record Snapshot(long version, String title, java.time.LocalDateTime updatedAt, long tabs, long sections) {}

  private Map<String, Snapshot> snapshot() {
    Map<String, Snapshot> out = new HashMap<>();
    for (Page p : pageRepo.findAll().collectList().block()) {
      long sections = sectionRepo.findAllByPageId(p.getId()).count().block();
      out.put(p.getKind() == com.ssasr.cms.page.PageKind.LINK ? "link:" + p.getMenuLabel() : p.getPath(),
          new Snapshot(p.getVersion(), p.getTitle(), p.getUpdatedAt(), tabRepo.countByPageId(p.getId()).block(), sections));
    }
    return out;
  }

  private static String key(SeedModel.SeedPage p) {
    return p.path() == null ? "link:" + p.menuLabel() : p.path();
  }

  @Test
  void anyStartingStateIsLeftAloneAndOnlyTheMissingPagesAreCreated() {
    SeedModel model = smallSeed();
    for (int round = 0; round < 25; round++) {
      long randomSeed = 1000 + round;
      Random random = new Random(randomSeed);
      cleaner.clean().block();

      // a starting state: a random subset of the pages exists (a page needs its parent, so a child is added only below an existing parent)
      seed.run(model).block();
      Set<String> kept = new HashSet<>();
      for (SeedModel.SeedPage p : model.pages()) {
        if (random.nextInt(3) != 0) kept.add(key(p));
      }
      for (SeedModel.SeedPage p : model.pages()) {
        if (kept.contains(key(p))) continue;
        Page existing = p.path() == null
            ? pageRepo.findAll().filter(x -> x.getKind() == com.ssasr.cms.page.PageKind.LINK).blockFirst()
            : pageRepo.findByPath(p.path()).block();
        // deleting a page needs its children gone first (the foreign key); a deleted parent takes its subtree along
        deleteWithChildren(existing);
        for (SeedModel.SeedPage q : model.pages()) {
          if (isBelow(model, q, p)) kept.remove(key(q));
        }
      }
      // an "Editor" changes some of the pages that are left
      for (Page p : pageRepo.findAll().collectList().block()) {
        if (random.nextInt(3) == 0) {
          p.setTitle("Edited " + p.getId());
          pageRepo.save(p).block();
          if (p.getKind() == com.ssasr.cms.page.PageKind.CONTENT) {
            sectionRepo.findAllByPageId(p.getId()).take(1).flatMap(s -> {
              s.setHeading("Edited heading");
              return sectionRepo.save(s);
            }).blockLast();
          }
        }
      }
      Map<String, Snapshot> before = snapshot();
      Set<String> missing = new HashSet<>();
      for (SeedModel.SeedPage p : model.pages()) if (!before.containsKey(key(p))) missing.add(key(p));

      String context = "round " + round + " (random seed " + randomSeed + ")";
      SeedService.Result first = seed.run(model).block();
      assertThat(first.pagesCreated()).as(context + ": created").isEqualTo(missing.size());
      assertThat(first.pagesSkipped()).as(context + ": skipped").isEqualTo(PAGES - missing.size());

      Map<String, Snapshot> after = snapshot();
      assertThat(after.keySet()).as(context + ": every page of the seed exists").containsExactlyInAnyOrderElementsOf(model.pages().stream().map(SeedIdempotenceTest::key).toList());
      for (Map.Entry<String, Snapshot> e : before.entrySet()) {
        assertThat(after.get(e.getKey())).as(context + ": page " + e.getKey() + " unchanged").isEqualTo(e.getValue());
      }

      // and again, and again: nothing happens
      for (int again = 0; again < 2; again++) {
        SeedService.Result next = seed.run(model).block();
        assertThat(next.pagesCreated()).as(context + ": run " + (again + 2)).isZero();
        assertThat(snapshot()).as(context + ": state after run " + (again + 2)).isEqualTo(after);
      }
    }
  }

  private void deleteWithChildren(Page page) {
    if (page == null) {
      return;
    }
    for (Page child : pageRepo.findByParentIdOrderBySortOrderAscIdAsc(page.getId()).collectList().block()) {
      deleteWithChildren(child);
    }
    pageRepo.delete(page).block();
  }

  /** True when {@code q} is {@code p} or lies below it in the seed's tree. */
  private static boolean isBelow(SeedModel model, SeedModel.SeedPage q, SeedModel.SeedPage p) {
    Map<String, SeedModel.SeedPage> byPath = new HashMap<>();
    model.pages().forEach(x -> {
      if (x.path() != null) byPath.put(x.path(), x);
    });
    SeedModel.SeedPage cursor = q;
    while (cursor != null) {
      if (cursor == p) return true;
      cursor = cursor.parentPath() == null ? null : byPath.get(cursor.parentPath());
    }
    return false;
  }

  // ---- a bad seed stops the run ----

  @Test
  void aBodyThatBreaksTheRulesStopsTheRunAndLeavesNoHalfPage() {
    SeedModel good = smallSeed();
    List<SeedModel.SeedPage> pages = new ArrayList<>(good.pages().subList(0, 3));
    SeedModel.SeedPage bad = new SeedModel.SeedPage("/bad", "CONTENT", "MAIN", null, "Bad", "Bad", 50, true, null, null,
        List.of(new SeedModel.SeedTab("main", "Main", false, List.of(
            new SeedModel.SeedSection("TOP", 10, "Fine", true, body("ok")),
            new SeedModel.SeedSection("TOP", 20, null, true, Json.of("{'type':'doc','content':[{'type':'script'}]}"))))));
    pages.add(bad);
    pages.add(good.pages().get(3));

    assertThatThrownBy(() -> seed.run(new SeedModel(pages, List.of())).block())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("/bad")
        .hasMessageContaining("rich-text rules");

    assertThat(pageRepo.findByPath("/p1").block()).isNotNull(); // pages before it are kept
    assertThat(pageRepo.findByPath("/bad").block()).isNull();
    assertThat(sectionRepo.count().block()).isEqualTo(sectionsOf(pages.subList(0, 3)));
  }

  private static long sectionsOf(List<SeedModel.SeedPage> pages) {
    return pages.stream().flatMap(p -> p.tabs().stream()).mapToLong(t -> t.sections().size()).sum();
  }

  @Test
  void anImageThatIsNotInTheMediaListStopsTheRun() {
    SeedModel.SeedPage page = new SeedModel.SeedPage("/pic", "CONTENT", "MAIN", null, "Pic", "Pic", 10, true, null, null,
        List.of(new SeedModel.SeedTab("main", "Main", false, List.of(new SeedModel.SeedSection("TOP", 10, null, true,
            Json.of("{'type':'doc','content':[{'type':'paragraph','content':[{'type':'image','attrs':{'mediaRef':'nothere.png'}}]}]}"))))));
    assertThatThrownBy(() -> seed.run(new SeedModel(List.of(page), List.of())).block())
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("nothere.png");
    assertThat(pageRepo.count().block()).isZero();
  }

  @Test
  void aPageWhoseParentIsMissingStopsTheRun() {
    SeedModel.SeedPage page = new SeedModel.SeedPage("/child", "CONTENT", "MAIN", "/nowhere", "Child", "Child", 10, true, null, null, List.of());
    assertThatThrownBy(() -> seed.run(new SeedModel(List.of(page), List.of())).block())
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("/nowhere");
  }

  // ---- the start-up hook ----

  @Test
  void theRunnerDoesNothingUnlessTheSeedIsSwitchedOn() throws Exception {
    SeedService service = mock(SeedService.class);
    when(service.run()).thenReturn(Mono.just(new SeedService.Result(0, 0, 0, 0)));
    SsasrProperties defaults = TestProps.defaults();

    new SeedRunner(service, defaults).run(new DefaultApplicationArguments());
    verify(service, never()).run();

    SsasrProperties on = new SsasrProperties(defaults.jwt(), defaults.imageDir(), defaults.allowedOrigins(), defaults.claimTerms(),
        defaults.login(), new SsasrProperties.Seed(true), defaults.bootstrapAdmin(), defaults.security(), defaults.web());
    new SeedRunner(service, on).run(new DefaultApplicationArguments());
    verify(service).run();
  }
}
