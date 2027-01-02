package com.luislipinski.trucklife.phase0.api;

import com.luislipinski.trucklife.phase0.domain.CdlFunding;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.DayOfWeek;

public record ObtainCdlRequest(
        @NotNull CdlFunding funding,
        @NotBlank @Size(max = 160) String carrierName,
        @NotNull DayOfWeek effectiveDay,
        @NotNull @Min(1) Integer expectedOperationalWeek,
        @NotNull BigDecimal expectedBalance
) {}
