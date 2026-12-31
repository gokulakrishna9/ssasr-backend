package com.ssasr.cms.chrome;

import jakarta.validation.constraints.NotNull;

/** Publishes the draft the Editor read ({@code version}); claim warnings need {@code acknowledgeClaims=true}. */
public record PublishSiteChromeRequest(@NotNull Long version, Boolean acknowledgeClaims) {}
