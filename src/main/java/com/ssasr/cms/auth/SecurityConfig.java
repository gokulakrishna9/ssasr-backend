package com.ssasr.cms.auth;

import com.ssasr.cms.common.config.SsasrProperties;
import com.ssasr.cms.common.web.ProblemResponseWriter;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.ReactiveAuthorizationManager;
import org.springframework.security.config.annotation.method.configuration.EnableReactiveMethodSecurity;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.header.XFrameOptionsServerHttpHeadersWriter;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * Stateless API security (Requirements 4.5, 4.6, 11.8).
 *
 * <ul>
 *   <li>Open: {@code /api/v1/auth/**} (login, refresh and logout have their own checks), {@code GET} of the public
 *       page, navigation and media endpoints, the API description, and {@code /actuator/health}.
 *   <li>{@code /api/v1/auth/change-password}: any signed-in user, also one who must change the password.
 *   <li>{@code /api/v1/admin/**}: a valid access token and no pending password change (401 / 403).
 *   <li>{@code /api/v1/admin/users/**} and every other Actuator endpoint: ADMIN. Deletes, copyright clearing and
 *       user management also carry {@code @PreAuthorize("hasRole('ADMIN')")} on the controller method.
 *   <li>Everything else is allowed here and ends in a 404 when no handler exists. A test lists every mapped
 *       endpoint and fails when one outside the open list is not under {@code /api/v1/admin}.
 * </ul>
 *
 * Login is our own endpoint, so Spring's user-details auto-configuration is excluded in application.yml: no
 * session, no form login, no HTTP Basic. A role change or deactivation shows in an access token only after it
 * expires (15 minutes); the refresh token is revoked at once, so no new token is issued.
 */
@Configuration
@EnableWebFluxSecurity
@EnableReactiveMethodSecurity
public class SecurityConfig {

  static final String ADMIN = "ADMIN";

  @Bean
  ReactiveJwtDecoder jwtDecoder(JwtService jwt) {
    return jwt.decoder();
  }

  @Bean
  SecurityWebFilterChain apiSecurity(ServerHttpSecurity http, CorsConfigurationSource cors, ReactiveJwtDecoder decoder,
      ProblemResponseWriter problems) {
    ServerAuthenticationEntryPoint unauthorized = (exchange, e) -> {
      exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
      return problems.write(exchange, HttpStatus.UNAUTHORIZED, "Unauthorized", "Sign in to continue.", null);
    };
    ServerAccessDeniedHandler forbidden = (exchange, e) -> exchange.getPrincipal()
        .map(principal -> principal instanceof Authentication a && passwordChangePending(a))
        .defaultIfEmpty(false)
        .flatMap(mustChange -> mustChange
            ? problems.write(exchange, HttpStatus.FORBIDDEN, "Forbidden", "Change your password before you continue.",
                Map.of("code", "PASSWORD_CHANGE_REQUIRED"))
            : problems.write(exchange, HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to do this.", null));

    JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
    authorities.setAuthoritiesClaimName(JwtService.ROLE_CLAIM);
    authorities.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(authorities);

    return http
        .csrf(ServerHttpSecurity.CsrfSpec::disable) // no cookie authenticates an API call; the refresh cookie is SameSite=Strict
        .cors(c -> c.configurationSource(cors))
        .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
        .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
        .logout(ServerHttpSecurity.LogoutSpec::disable)
        .requestCache(c -> c.requestCache(NoOpServerRequestCache.getInstance()))
        .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
        // Cache-Control is set by SecurityHeadersFilter and by the public endpoints, not by Spring Security.
        .headers(h -> h.cache(ServerHttpSecurity.HeaderSpec.CacheSpec::disable)
            // The site's own pages may frame each other (admin preview); no other site may (WebsiteHeadersFilter).
            .frameOptions(f -> f.mode(XFrameOptionsServerHttpHeadersWriter.Mode.SAMEORIGIN)))
        .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
        .oauth2ResourceServer(o -> o
            .authenticationEntryPoint(unauthorized)
            .accessDeniedHandler(forbidden)
            .jwt(j -> j.jwtDecoder(decoder).jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(converter))))
        .authorizeExchange(a -> a
            .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
            .pathMatchers("/api/v1/auth/change-password").authenticated()
            .pathMatchers("/api/v1/auth/**").permitAll()
            .pathMatchers(HttpMethod.GET, "/api/v1/pages", "/api/v1/navigation", "/api/v1/site-chrome", "/api/v1/media/**").permitAll()
            .pathMatchers(HttpMethod.GET, "/api/v1/openapi.json/**", "/api/v1/docs", "/api/v1/swagger-ui/**", "/webjars/**").permitAll()
            .pathMatchers("/actuator/health", "/actuator/health/**").permitAll()
            .pathMatchers("/actuator/**").access(signedIn(ADMIN))
            .pathMatchers("/api/v1/admin/users", "/api/v1/admin/users/**").access(signedIn(ADMIN))
            .pathMatchers("/api/v1/admin/**").access(signedIn(null))
            .anyExchange().permitAll())
        .build();
  }

  /** A valid token, no password change pending, and (when given) the role. */
  static ReactiveAuthorizationManager<AuthorizationContext> signedIn(String requiredRole) {
    return (authentication, context) -> authentication
        .filter(Authentication::isAuthenticated)
        .<AuthorizationResult>map(a -> new AuthorizationDecision(!passwordChangePending(a) && (requiredRole == null || hasRole(a, requiredRole))))
        .defaultIfEmpty(new AuthorizationDecision(false));
  }

  private static boolean passwordChangePending(Authentication a) {
    return a.getPrincipal() instanceof Jwt jwt && Boolean.TRUE.equals(jwt.getClaim(JwtService.PASSWORD_CHANGE_CLAIM));
  }

  private static boolean hasRole(Authentication a, String role) {
    return a.getAuthorities().stream().anyMatch(g -> g.getAuthority().equals("ROLE_" + role));
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(SsasrProperties properties) {
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    if (!properties.allowedOrigins().isEmpty()) {
      CorsConfiguration config = new CorsConfiguration();
      config.setAllowedOrigins(properties.allowedOrigins());
      config.setAllowedMethods(List.of(
          HttpMethod.GET.name(), HttpMethod.POST.name(), HttpMethod.PUT.name(),
          HttpMethod.PATCH.name(), HttpMethod.DELETE.name(), HttpMethod.OPTIONS.name()));
      config.setAllowedHeaders(List.of("Authorization", "Content-Type", "If-None-Match", "X-Request-Id"));
      config.setExposedHeaders(List.of("X-Request-Id", "ETag", "Retry-After", "Location"));
      config.setAllowCredentials(true); // the refresh-token cookie
      config.setMaxAge(3600L);
      source.registerCorsConfiguration("/api/**", config);
    }
    return source;
  }
}
