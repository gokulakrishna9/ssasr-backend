package com.ssasr.cms.common.web;

import io.micrometer.context.ContextRegistry;
import jakarta.annotation.PostConstruct;
import org.slf4j.MDC;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Hooks;

/**
 * Copies the correlation ID from the Reactor context into the logging MDC, so each log line of a request
 * carries it even when the work moves between threads.
 */
@Configuration
public class ReactorContextConfig {

  @PostConstruct
  void enable() {
    ContextRegistry registry = ContextRegistry.getInstance();
    registry.removeThreadLocalAccessor(CorrelationIdFilter.CONTEXT_KEY);
    registry.registerThreadLocalAccessor(
        CorrelationIdFilter.CONTEXT_KEY,
        () -> MDC.get(CorrelationIdFilter.CONTEXT_KEY),
        value -> MDC.put(CorrelationIdFilter.CONTEXT_KEY, value),
        () -> MDC.remove(CorrelationIdFilter.CONTEXT_KEY));
    Hooks.enableAutomaticContextPropagation();
  }
}
