package com.luislipinski.trucklife.phase0.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;

public record HireRequest(
        @NotBlank @Size(max = 160) String companyName,
        @NotNull DayOfWeek effectiveDay,
        @NotNull @Min(1) Integer expectedOperationalWeek
) {}
