package com.luislipinski.trucklife.payroll.application;

import com.luislipinski.trucklife.trip.persistence.TripEntity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Keeps the work done before a promotion under the previous rule: only what happens after it earns the new pay.
 * From Level 2 to Level 3 nothing needs to be split, because each trip already carries its own payment category.
 */
@Component
public class PayrollWorkSplitter {
    private static final TypeReference<Map<String, Object>> SNAPSHOT_TYPE = new TypeReference<>() {};
    private static final int WORKDAYS_PER_WEEK = 5;

    private final ObjectMapper objectMapper;

    public PayrollWorkSplitter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public PayrollWork split(List<WeekLevel> weeks, List<TripEntity> trips) {
        List<TripEntity> salaried = new ArrayList<>();
        List<TripEntity> mileage = new ArrayList<>();
        BigDecimal salariedWeeks = BigDecimal.ZERO;
        for (WeekLevel week : weeks) {
            int workedDays = 0;
            for (TripEntity trip : trips) {
                if (trip.getOperationalWeek() != week.operationalWeek()) continue;
                if (week.closingLevel() <= 1 || levelAtRegistration(trip, week.closingLevel()) <= 1) {
                    salaried.add(trip);
                    workedDays = Math.max(workedDays, workdayOfArrival(trip));
                } else {
                    mileage.add(trip);
                }
            }
            salariedWeeks = salariedWeeks.add(week.closingLevel() <= 1
                    ? BigDecimal.ONE
                    : BigDecimal.valueOf(workedDays).divide(BigDecimal.valueOf(WORKDAYS_PER_WEEK), 4, RoundingMode.HALF_UP));
        }
        BigDecimal share = weeks.isEmpty()
                ? BigDecimal.ZERO
                : salariedWeeks.divide(BigDecimal.valueOf(weeks.size()), 4, RoundingMode.HALF_UP);
        return new PayrollWork(salaried, mileage, share);
    }

    /** The salary covers Monday to Friday; a trip that ends on the weekend or in the next week fills the whole week. */
    private int workdayOfArrival(TripEntity trip) {
        int departure = trip.getDepartureDay().getValue();
        int arrival = trip.getArrivalDay().getValue();
        return arrival < departure ? WORKDAYS_PER_WEEK : Math.min(WORKDAYS_PER_WEEK, arrival);
    }

    /** Trips registered before this information existed keep following the level of the closing. */
    private int levelAtRegistration(TripEntity trip, int fallback) {
        String json = trip.getBaseSnapshotJson();
        if (json == null || json.isBlank()) return fallback;
        try {
            Object level = objectMapper.readValue(json.getBytes(StandardCharsets.UTF_8), SNAPSHOT_TYPE).get("careerLevel");
            return level == null ? fallback : Integer.parseInt(String.valueOf(level));
        } catch (JacksonException | NumberFormatException exception) {
            return fallback;
        }
    }

    public record WeekLevel(int operationalWeek, int closingLevel) {}
}
