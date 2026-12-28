package com.ssasr.cms.page;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** All ids of the list being reordered, in the new order. A list that differs from the current one is a 409. */
public record OrderRequest(@NotNull @Size(max = 100) List<Long> ids) {}