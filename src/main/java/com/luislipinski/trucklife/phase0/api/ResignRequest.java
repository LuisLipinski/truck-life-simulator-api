package com.luislipinski.trucklife.phase0.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;

public record ResignRequest(
        @NotNull DayOfWeek effectiveDay,
        @NotNull @Min(1) Integer expectedOperationalWeek
) {}
