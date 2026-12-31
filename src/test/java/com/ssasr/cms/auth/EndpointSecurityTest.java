package com.ssasr.cms.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssasr.cms.common.TestApi;
import com.ssasr.cms.testsupport.MySqlIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.reactive.result.method.RequestMappingInfo;
import org.springframework.web.reactive.result.method.annotation.RequestMappingHandlerMapping;

/**
 * A safety net for the access rules in {@link SecurityConfig}. They allow every path that is not under
 * {@code /api/v1/admin} (a path with no handler then ends in a 404), so a new endpoint added outside the admin
 * area would silently be public. This test lists every mapped endpoint of the real application and fails when
 * one is open without being on the list of public endpoints below. Add a path to the list only on purpose.
 */
class EndpointSecurityTest extends MySqlIntegrationTest {

  /** The only open endpoints. Requirement 4.6 and design "Roles". Extend this list in the task that adds one. */
  private static final Map<String, Set<HttpMethod>> PUBLIC = Map.of(
      "/api/v1/auth/login", Set.of(HttpMethod.POST),
      "/api/v1/auth/refresh", Set.of(HttpMethod.POST),
      "/api/v1/auth/logout", Set.of(HttpMethod.POST),
      "/api/v1/media/{id}", Set.of(HttpMethod.GET),
      // a cleared file by its key, for the built-in pages (layout spec, Requirement 12.8)
      "/api/v1/media/key/{key}", Set.of(HttpMethod.GET),
      "/api/v1/pages", Set.of(HttpMethod.GET),
      "/api/v1/navigation", Set.of(HttpMethod.GET),
      // the published header and footer (layout spec, Requirement 15.8)
      "/api/v1/site-chrome", Set.of(HttpMethod.GET));

  /** Signed-in, but not under /admin: password change. */
  private static final Set<String> SIGNED_IN = Set.of("/api/v1/auth/change-password");

  /** Actuator registers a second handler mapping for its own controllers, so the application one is named. */
  @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;

  private record Endpoint(String path, Set<HttpMethod> methods, HandlerMethod handler) {}

  private List<Endpoint> endpoints() {
    List<Endpoint> all = new ArrayList<>();
    mapping.getHandlerMethods().forEach((info, handler) -> {
      if (handler.getBeanType().equals(TestApi.class) || handler.getBeanType().getName().startsWith("org.springdoc")
          || handler.getBeanType().getName().startsWith("org.springframework.boot")) {
        return; // test-only endpoints, the API description, and Boot's error handling
      }
      for (String pattern : patterns(info)) {
        Set<HttpMethod> methods = new java.util.HashSet<>();
        info.getMethodsCondition().getMethods().forEach(m -> methods.add(HttpMethod.valueOf(m.name())));
        all.add(new Endpoint(pattern, methods, handler));
      }
    });
    return all;
  }

  private static List<String> patterns(RequestMappingInfo info) {
    return info.getPatternsCondition().getPatterns().stream().map(p -> p.getPatternString()).toList();
  }

  @Test
  void theApplicationHasEndpointsToCheck() {
    assertThat(endpoints()).extracting(Endpoint::path).contains("/api/v1/auth/login", "/api/v1/admin/users");
  }

  @Test
  void everyEndpointIsUnderAdminOrOnTheListOfPublicOnes() {
    List<String> unexpected = new ArrayList<>();
    for (Endpoint e : endpoints()) {
      boolean admin = e.path().startsWith("/api/v1/admin/") || e.path().equals("/api/v1/admin");
      boolean listedPublic = PUBLIC.containsKey(e.path()) && PUBLIC.get(e.path()).containsAll(e.methods()) && !e.methods().isEmpty();
      boolean signedIn = SIGNED_IN.contains(e.path());
      if (!admin && !listedPublic && !signedIn) {
        unexpected.add("%s %s (%s)".formatted(e.methods(), e.path(), e.handler().getShortLogMessage()));
      }
    }
    assertThat(unexpected).as("endpoints that are open to everyone but not on the public list").isEmpty();
  }

  @Test
  void everyDeleteEndpointUnderAdminRequiresTheAdminRole() {
    List<String> missing = new ArrayList<>();
    for (Endpoint e : endpoints()) {
      if (e.methods().contains(HttpMethod.DELETE) && !hasAdminRule(e.handler())) {
        missing.add(e.path() + " (" + e.handler().getShortLogMessage() + ")");
      }
    }
    assertThat(missing).as("DELETE endpoints without @PreAuthorize(hasRole('ADMIN'))").isEmpty();
  }

  @Test
  void everyUserManagementEndpointRequiresTheAdminRole() {
    List<Endpoint> users = endpoints().stream().filter(e -> e.path().startsWith("/api/v1/admin/users")).toList();
    assertThat(users).isNotEmpty().allSatisfy(e -> assertThat(hasAdminRule(e.handler())).as(e.path()).isTrue());
  }

  @Test
  void everyCopyrightEndpointRequiresTheAdminRole() {
    List<Endpoint> copyright = endpoints().stream().filter(e -> e.path().endsWith("/copyright")).toList();
    assertThat(copyright).isNotEmpty().allSatisfy(e -> assertThat(hasAdminRule(e.handler())).as(e.path()).isTrue());
  }

  private static boolean hasAdminRule(HandlerMethod handler) {
    PreAuthorize onMethod = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
    PreAuthorize onClass = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
    return (onMethod != null && onMethod.value().contains("hasRole('ADMIN')"))
        || (onClass != null && onClass.value().contains("hasRole('ADMIN')"));
  }
}
