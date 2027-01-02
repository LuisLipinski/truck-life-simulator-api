package com.luislipinski.trucklife.shared.rules;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Limits that keep the simulated economy believable.
 *
 * @param maxAverageSpeedMiles highest average speed accepted for an ATS trip, in miles per hour
 * @param maxAverageSpeedKilometers highest average speed accepted for an ETS2 trip, in kilometers per hour
 * @param personalLoanIncomeShare share of the recent gross income that loan installments may use
 */
@ConfigurationProperties("career-rules")
public record CareerRulesProperties(
        @DefaultValue("100") BigDecimal maxAverageSpeedMiles,
        @DefaultValue("160") BigDecimal maxAverageSpeedKilometers,
        @DefaultValue("0.30") BigDecimal personalLoanIncomeShare
) {

    public CareerRulesProperties {
        requirePositive(maxAverageSpeedMiles, "career-rules.max-average-speed-miles");
        requirePositive(maxAverageSpeedKilometers, "career-rules.max-average-speed-kilometers");
        requirePositive(personalLoanIncomeShare, "career-rules.personal-loan-income-share");
    }

    private static void requirePositive(BigDecimal value, String name) {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException(name + " must be greater than zero");
        }
    }
}
