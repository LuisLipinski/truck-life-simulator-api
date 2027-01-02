package com.luislipinski.trucklife.phase0.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.phase0.domain.CdlFunding;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.UUID;

public interface CdlOperations {

    Status status(UUID userId, CareerGame game, UUID careerId);

    Status obtain(UUID userId, CareerGame game, UUID careerId, ObtainCommand command);

    record ObtainCommand(CdlFunding funding, String carrierName, DayOfWeek effectiveDay,
                         int expectedOperationalWeek, BigDecimal expectedBalance) {}

    /**
     * @param weekOpen         deliveries of the current week still wait for the payslip
     * @param sponsorshipDebt  what is owed to the carrier that paid the school, until Level 2
     */
    record Status(UUID careerId, short currentPhase, String companyName, BigDecimal balance, String currency,
                  BigDecimal schoolPrice, long deliveries, BigDecimal averageRating, int requiredDeliveries,
                  BigDecimal requiredRating, boolean sponsorshipAvailable, boolean weekOpen,
                  BigDecimal sponsorshipDebt, String policyVersion) {}
}
