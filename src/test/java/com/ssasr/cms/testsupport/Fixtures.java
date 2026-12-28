package com.ssasr.cms.testsupport;

import com.ssasr.cms.auth.AppUser;
import com.ssasr.cms.auth.Role;
import com.ssasr.cms.media.Media;
import com.ssasr.cms.page.Page;
import com.ssasr.cms.page.PageKind;
import com.ssasr.cms.page.PageSection;
import com.ssasr.cms.page.PageState;
import com.ssasr.cms.page.PageTab;
import com.ssasr.cms.page.Placement;
import com.ssasr.cms.page.Site;
import java.time.LocalDateTime;

/** Valid, unsaved entities with sensible defaults. Tests change only the fields they care about. */
public final class Fixtures {

  /** A fixed UTC time with milliseconds, to check that DATETIME(3) keeps them. */
  public static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 27, 10, 0, 0, 123_000_000);

  private Fixtures() {}

  public static AppUser user(String email) {
    AppUser u = new AppUser();
    u.setEmail(email);
    u.setPasswordHash("{bcrypt}$2a$12$placeholderplaceholderplaceholderplaceholderplaceholde");
    u.setDisplayName("Test " + email);
    u.setRole(Role.EDITOR);
    u.setActive(true);
    u.setCreatedAt(T0);
    return u;
  }

  public static Page page(String path) {
    Page p = new Page();
    p.setSite(Site.MAIN);
    p.setPath(path);
    p.setKind(PageKind.CONTENT);
    p.setTitle("Title of " + path);
    p.setMenuLabel("Menu " + path);
    p.setShowInMenu(true);
    p.setSortOrder(0);
    p.setState(PageState.DRAFT);
    p.setCreatedAt(T0);
    p.setUpdatedAt(T0);
    return p;
  }

  public static PageTab tab(long pageId, String slug) {
    PageTab t = new PageTab();
    t.setPageId(pageId);
    t.setSlug(slug);
    t.setTitle("Tab " + slug);
    t.setSortOrder(10);
    t.setVisible(true);
    t.setCreatedAt(T0);
    t.setUpdatedAt(T0);
    return t;
  }

  public static PageSection section(long tabId, int sortOrder) {
    PageSection s = new PageSection();
    s.setTabId(tabId);
    s.setPlacement(Placement.TOP);
    s.setSortOrder(sortOrder);
    s.setHeading("Section " + sortOrder);
    s.setBody(doc("Text " + sortOrder));
    s.setVisible(true);
    s.setCreatedAt(T0);
    s.setUpdatedAt(T0);
    return s;
  }

  public static Media media(String fileName) {
    Media m = new Media();
    m.setFileName(fileName);
    m.setOriginalName("original-" + fileName);
    m.setContentType("image/png");
    m.setSizeBytes(1234);
    m.setWidth(100);
    m.setHeight(50);
    m.setCopyrightCleared(false);
    m.setCreatedAt(T0);
    return m;
  }

  /** A TipTap document with one paragraph. {@code text} must not need JSON escaping. */
  public static String doc(String text) {
    return "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"" + text + "\"}]}]}";
  }
}
