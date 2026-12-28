package com.ssasr.cms.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base class for tests that need the real database: the whole application context on a MySQL 8.4
 * Testcontainers instance, with the schema created by Flyway. One container is started per test run and
 * shared by every subclass (and so is the Spring context, because the annotations and properties are the
 * same). Tables are emptied before each test. The clock is a {@link MutableClock}; BCrypt is cheap (cost 4).
 */
@SpringBootTest
@AutoConfigureWebTestClient
@Import(TestClockConfig.class)
public abstract class MySqlIntegrationTest {

  /** A secret of at least 32 bytes. Not a real secret. */
  public static final String TEST_JWT_SECRET = "integration-test-secret-0123456789-abcdefghij";

  protected static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

  /** Uploaded test images go here, not into the project's data directory. One per test run. */
  protected static final Path IMAGE_DIR;
  static {
    MYSQL.start();
    try {
      IMAGE_DIR = Files.createTempDirectory("ssasr-test-images");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("spring.r2dbc.url", () -> String.format(
        "r2dbc:mysql://%s:%d/%s?sslMode=disabled&allowPublicKeyRetrieval=true",
        MYSQL.getHost(), MYSQL.getMappedPort(3306), MYSQL.getDatabaseName()));
    registry.add("spring.r2dbc.username", MYSQL::getUsername);
    registry.add("spring.r2dbc.password", MYSQL::getPassword);
    registry.add("spring.flyway.url", MYSQL::getJdbcUrl);
    registry.add("spring.flyway.user", MYSQL::getUsername);
    registry.add("spring.flyway.password", MYSQL::getPassword);
    registry.add("ssasr.jwt.secret", () -> TEST_JWT_SECRET);
    registry.add("ssasr.security.bcrypt-strength", () -> "4");
    registry.add("ssasr.image-dir", IMAGE_DIR::toString);
  }

  @Autowired protected DatabaseCleaner cleaner;

  @BeforeEach
  void cleanTables() {
    cleaner.clean().block();
  }
}
