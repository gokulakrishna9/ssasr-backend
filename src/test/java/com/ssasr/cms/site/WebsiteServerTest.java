package com.ssasr.cms.site;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.CmsApplication;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import com.ssasr.cms.testsupport.TestWebsite;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Requirements 3.5 and 2.1 on a real Netty server: compression of text files and HEAD answers. The application is
 * started on its own with the website folder (settings as command-line arguments, see FailedMigrationTest).
 */
class WebsiteServerTest extends MySqlIntegrationTest {

  private static ConfigurableApplicationContext app;
  private static String base;
  private static final HttpClient HTTP = HttpClient.newHttpClient();

  @BeforeAll
  static void start() {
    Path root = TestWebsite.create();
    String r2dbc = "r2dbc:mysql://%s:%d/%s?sslMode=disabled&allowPublicKeyRetrieval=true"
        .formatted(MYSQL.getHost(), MYSQL.getMappedPort(3306), MYSQL.getDatabaseName());
    String[] args = {
        "--server.port=0",
        "--spring.main.banner-mode=off",
        "--ssasr.jwt.secret=" + TEST_JWT_SECRET,
        "--ssasr.image-dir=" + IMAGE_DIR,
        "--ssasr.web.dir=" + root,
        "--spring.r2dbc.url=" + r2dbc,
        "--spring.r2dbc.username=" + MYSQL.getUsername(),
        "--spring.r2dbc.password=" + MYSQL.getPassword(),
        "--spring.flyway.url=" + MYSQL.getJdbcUrl(),
        "--spring.flyway.user=" + MYSQL.getUsername(),
        "--spring.flyway.password=" + MYSQL.getPassword()
    };
    app = new SpringApplicationBuilder(CmsApplication.class).web(WebApplicationType.REACTIVE).run(args);
    int port = ((WebServerApplicationContext) app).getWebServer().getPort();
    base = "http://localhost:" + port;
  }

  @AfterAll
  static void stop() {
    if (app != null) {
      app.close();
    }
  }

  private static HttpResponse<byte[]> send(String method, String path, String acceptEncoding) throws Exception {
    HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path)).method(method, HttpRequest.BodyPublishers.noBody());
    if (acceptEncoding != null) {
      request.header("Accept-Encoding", acceptEncoding);
    }
    return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
  }

  @Test
  void textFilesAreCompressedWhenTheBrowserAcceptsIt() throws Exception {
    HttpResponse<byte[]> gzip = send("GET", "/" + TestWebsite.BUNDLE, "gzip");
    assertThat(gzip.statusCode()).isEqualTo(200);
    assertThat(gzip.headers().firstValue("Content-Encoding")).hasValue("gzip");
    try (var in = new GZIPInputStream(new ByteArrayInputStream(gzip.body()))) {
      assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo(TestWebsite.BUNDLE_TEXT);
    }
    assertThat(gzip.body().length).isLessThan(TestWebsite.BUNDLE_TEXT.length());

    HttpResponse<byte[]> plain = send("GET", "/" + TestWebsite.BUNDLE, null);
    assertThat(plain.headers().firstValue("Content-Encoding")).isEmpty();
    assertThat(new String(plain.body(), StandardCharsets.UTF_8)).isEqualTo(TestWebsite.BUNDLE_TEXT);
  }

  @Test
  void smallFilesAndImagesAreNotCompressed() throws Exception {
    assertThat(send("GET", "/robots.txt", "gzip").headers().firstValue("Content-Encoding")).isEmpty();
    assertThat(send("GET", "/assets/images/logo.png", "gzip").headers().firstValue("Content-Encoding")).isEmpty();
  }

  @Test
  void headHasTheHeadersOfGetAndNoBody() throws Exception {
    HttpResponse<byte[]> head = send("HEAD", "/" + TestWebsite.BUNDLE, null);
    assertThat(head.statusCode()).isEqualTo(200);
    assertThat(head.body()).isEmpty();
    assertThat(head.headers().firstValue("Content-Type")).hasValueSatisfying(t -> assertThat(t).startsWith("text/javascript"));
    assertThat(head.headers().firstValue("ETag")).isPresent();

    HttpResponse<byte[]> page = send("HEAD", "/biophoton/about", null);
    assertThat(page.statusCode()).isEqualTo(200);
    assertThat(page.body()).isEmpty();
  }

  /** Requirement 4.9: no software name or version in the headers, also for errors. */
  @Test
  void noServerHeaderIsSent() throws Exception {
    for (String path : new String[] {"/", "/" + TestWebsite.BUNDLE, "/assets/missing.js", "/api/v1/no-such", "/healthz"}) {
      HttpResponse<byte[]> response = send("GET", path, null);
      assertThat(response.headers().firstValue("Server")).as(path).isEmpty();
      assertThat(response.headers().firstValue("X-Powered-By")).as(path).isEmpty();
    }
  }

  @Test
  void theSpaPageAndTheApiShareTheServer() throws Exception {
    HttpResponse<byte[]> page = send("GET", "/admin/pages", "gzip");
    assertThat(page.statusCode()).isEqualTo(200);
    assertThat(page.headers().firstValue("Cache-Control")).hasValue("no-cache");
    assertThat(send("GET", "/api/v1/navigation", null).statusCode()).isEqualTo(200);
    assertThat(send("GET", "/actuator/health/liveness", null).statusCode()).isEqualTo(200);
  }
}
