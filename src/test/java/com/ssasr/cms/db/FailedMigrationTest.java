package com.ssasr.cms.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ssasr.cms.CmsApplication;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** Requirement 2.4: the application stops when Flyway cannot bring the schema up to date. */
class FailedMigrationTest extends MySqlIntegrationTest {

  @Test
  void applicationDoesNotStartWhenAMigrationFails() throws Exception {
    // Reuses the shared MySQL container but a database of its own, so the real schema is untouched.
    var mysql = MYSQL;
    String rootJdbc = "jdbc:mysql://%s:%d/".formatted(mysql.getHost(), mysql.getMappedPort(3306));
    try (Connection c = DriverManager.getConnection(rootJdbc, "root", mysql.getPassword());
         Statement s = c.createStatement()) {
      s.execute("DROP DATABASE IF EXISTS ssasr_failing");
      s.execute("CREATE DATABASE ssasr_failing CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
    }

    String r2dbc = "r2dbc:mysql://%s:%d/ssasr_failing?sslMode=disabled&allowPublicKeyRetrieval=true"
        .formatted(mysql.getHost(), mysql.getMappedPort(3306));
    String jdbc = rootJdbc + "ssasr_failing?allowPublicKeyRetrieval=true&useSSL=false";

    // Command-line arguments have the highest precedence. Properties given to the builder would be
    // defaults, and application.yml (which needs SSASR_DB_* variables) would override them.
    String[] args = {
        "--server.port=0",
        "--spring.main.banner-mode=off",
        "--ssasr.jwt.secret=" + TEST_JWT_SECRET,
        "--ssasr.image-dir=" + IMAGE_DIR,
        "--spring.r2dbc.url=" + r2dbc,
        "--spring.r2dbc.username=root",
        "--spring.r2dbc.password=" + mysql.getPassword(),
        "--spring.flyway.url=" + jdbc,
        "--spring.flyway.user=root",
        "--spring.flyway.password=" + mysql.getPassword(),
        "--spring.flyway.locations=classpath:db/failing"
    };
    SpringApplicationBuilder app = new SpringApplicationBuilder(CmsApplication.class).web(WebApplicationType.REACTIVE);
    assertThatThrownBy(() -> app.run(args)).hasStackTraceContaining("V1__broken");

    // Nothing was recorded as applied: the failed migration is not marked as a success.
    try (Connection c = DriverManager.getConnection(jdbc, "root", mysql.getPassword());
         Statement s = c.createStatement();
         var rs = s.executeQuery("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1")) {
      rs.next();
      assertThat(rs.getInt(1)).isZero();
    }
  }
}
