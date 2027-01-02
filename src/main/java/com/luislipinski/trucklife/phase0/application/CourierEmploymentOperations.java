package com.luislipinski.trucklife.phase0.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.UUID;

/** A courier with an owned car chooses between a company and working on their own account. */
public interface CourierEmploymentOperations {

    Employment resign(UUID userId, CareerGame game, UUID careerId, ResignCommand command);

    Employment hire(UUID userId, CareerGame game, UUID careerId, HireCommand command);

    record ResignCommand(DayOfWeek effectiveDay, int expectedOperationalWeek) {}

    record HireCommand(String companyName, DayOfWeek effectiveDay, int expectedOperationalWeek) {}

    /** @param settlement what the previous company paid at the exit */
    record Employment(UUID careerId, boolean selfEmployed, String companyName, BigDecimal balance, String currency,
                      BigDecimal settlement) {}
}
