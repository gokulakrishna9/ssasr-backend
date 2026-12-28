package com.ssasr.cms.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import com.ssasr.cms.auth.JwtService;
import com.ssasr.cms.auth.SecurityConfig;
import com.ssasr.cms.common.config.ClockConfig;
import com.ssasr.cms.common.config.PropertiesConfig;
import com.ssasr.cms.common.web.ProblemResponseWriter;
import com.ssasr.cms.common.web.ReactorContextConfig;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;

/** The web layer of the application (filters, error handler, security frame) with {@link TestApi} and no database. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@WebFluxTest(controllers = TestApi.class, properties = {"ssasr.jwt.secret=" + WebBasicsTest.SECRET, "ssasr.security.bcrypt-strength=4"})
@Import({SecurityConfig.class, JwtService.class, ProblemResponseWriter.class, ReactorContextConfig.class, ClockConfig.class, PropertiesConfig.class})
public @interface WebBasicsTest {
  /** The JWT secret used by web-layer tests. Not a real secret. */
  String SECRET = "web-layer-test-secret-0123456789-abcdefghijkl";
}
