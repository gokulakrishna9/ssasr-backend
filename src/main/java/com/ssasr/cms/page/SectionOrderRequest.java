package com.ssasr.cms.page;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The section ids of one placement of a tab, in the new order. */
public record SectionOrderRequest(@NotNull Placement placement, @NotNull @Size(max = 100) List<Long> ids) {}