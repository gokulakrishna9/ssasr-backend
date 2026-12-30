package com.ssasr.cms.site;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.common.WebBasicsTest;
import com.ssasr.cms.testsupport.TestProps;
import com.ssasr.cms.testsupport.TestWebsite;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Requirement 5.2: without a usable website directory the backend starts and serves the API only. */
@WebBasicsTest
@Import({WebsiteRouter.class, WebsiteFiles.class})
class WebsiteNotConfiguredTest {

  @Autowired WebTestClient web;

  @Test
  void withoutTheSettingWebsitePathsGet404AndTheApiWorks() {
    web.get().uri("/about").exchange().expectStatus().isNotFound()
        .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    web.get().uri("/").exchange().expectStatus().isNotFound();
    web.get().uri("/api/v1/test/ok").exchange().expectStatus().isOk();
    web.get().uri("/healthz").exchange().expectStatus().isOk();
  }

  @Test
  void aFolderWithoutIndexHtmlOrWithoutTheNoncePlaceholderIsNotServed() throws Exception {
    assertThat(new WebsiteFiles(TestProps.withWebDir(null)).available()).isFalse();
    assertThat(new WebsiteFiles(TestProps.withWebDir("")).available()).isFalse();
    assertThat(new WebsiteFiles(TestProps.withWebDir("does/not/exist")).available()).isFalse();

    Path empty = Files.createTempDirectory("ssasr-web-empty");
    assertThat(new WebsiteFiles(TestProps.withWebDir(empty.toString())).available()).isFalse();

    Path noPlaceholder = Files.createTempDirectory("ssasr-web-plain");
    Files.writeString(noPlaceholder.resolve("index.html"), "<html><body>plain</body></html>", StandardCharsets.UTF_8);
    assertThat(new WebsiteFiles(TestProps.withWebDir(noPlaceholder.toString())).available()).isFalse();

    assertThat(new WebsiteFiles(TestProps.withWebDir(TestWebsite.create().toString())).available()).isTrue();
  }
}
