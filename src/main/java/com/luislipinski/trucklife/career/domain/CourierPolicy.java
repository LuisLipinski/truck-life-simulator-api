package com.luislipinski.trucklife.career.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.util.Collection;

/** Rules of Phase 0, when the driver works as a courier until obtaining the CDL. */
public final class CourierPolicy {
    public static final String VERSION = "phase0-courier-2027-v1";
    public static final String SOURCE =
            "https://www.bls.gov/ooh/transportation-and-material-moving/delivery-truck-drivers-and-driver-sales-workers.htm";
    public static final short PHASE = 0;

    /** Light truck drivers earn 77% of what heavy truck drivers do (BLS medians, May 2024). */
    public static final BigDecimal SALARY_SHARE = new BigDecimal("0.77");
    /** A courier starts in a shared home and pays half of the rent. */
    public static final BigDecimal SHARED_RENT_SHARE = new BigDecimal("0.50");

    public static final BigDecimal BONUS_SHARE = new BigDecimal("0.05");
    public static final BigDecimal BONUS_MINIMUM_RATING = new BigDecimal("4.50");
    public static final int BONUS_MINIMUM_DELIVERIES = 3;

    public static final BigDecimal CDL_SCHOOL_PRICE_USD = new BigDecimal("5000.00");
    public static final int SPONSORSHIP_MINIMUM_DELIVERIES = 10;
    public static final BigDecimal SPONSORSHIP_MINIMUM_RATING = new BigDecimal("4.00");

    public static final String OWN_ACCOUNT_VERSION = "phase0-own-account-2027-v1";
    /** What a client pays per mile: below the cargo van market, because a car carries less. */
    public static final BigDecimal OWN_RATE_PER_MILE_USD = new BigDecimal("1.40");
    /** Fuel, maintenance, insurance and wear of a car: IRS standard mileage rate for 2027. */
    public static final BigDecimal CAR_COST_PER_MILE_USD = new BigDecimal("0.765");
    /** Social Security and Medicare paid by who has no employer, due on 92.35% of the profit. */
    public static final BigDecimal SELF_EMPLOYMENT_TAX = new BigDecimal("0.153");
    public static final BigDecimal SELF_EMPLOYMENT_TAX_BASE = new BigDecimal("0.9235");

    /** Monday to Friday: the hours that belong to the company. */
    public static final LocalTime WORKDAY_START = LocalTime.of(7, 0);
    public static final LocalTime WORKDAY_END = LocalTime.of(15, 30);
    public static final int WORKDAYS_PER_WEEK = 5;

    private CourierPolicy() {}

    public static boolean isCourier(short careerPhase) {
        return careerPhase == PHASE;
    }

    /** Average of the customer ratings, or zero when there is none. */
    public static BigDecimal averageRating(Collection<Short> ratings) {
        if (ratings.isEmpty()) return BigDecimal.ZERO.setScale(2);
        int total = ratings.stream().mapToInt(Short::intValue).sum();
        return BigDecimal.valueOf(total).divide(BigDecimal.valueOf(ratings.size()), 2, RoundingMode.HALF_UP);
    }

    public static boolean earnsBonus(Collection<Short> weekRatings) {
        return weekRatings.size() >= BONUS_MINIMUM_DELIVERIES
                && averageRating(weekRatings).compareTo(BONUS_MINIMUM_RATING) >= 0;
    }

    public static boolean earnsSponsorship(long deliveries, BigDecimal averageRating) {
        return deliveries >= SPONSORSHIP_MINIMUM_DELIVERIES
                && averageRating.compareTo(SPONSORSHIP_MINIMUM_RATING) >= 0;
    }

    public static BigDecimal cdlSchoolPrice(BigDecimal exchangeRate) {
        return CDL_SCHOOL_PRICE_USD.multiply(exchangeRate).setScale(2, RoundingMode.HALF_UP);
    }
}
