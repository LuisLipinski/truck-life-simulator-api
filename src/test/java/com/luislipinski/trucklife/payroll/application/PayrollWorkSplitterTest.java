package com.luislipinski.trucklife.payroll.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.luislipinski.trucklife.payroll.application.PayrollWorkSplitter.WeekLevel;
import com.luislipinski.trucklife.trip.domain.TripPaymentCategory;
import com.luislipinski.trucklife.trip.domain.TripSource;
import com.luislipinski.trucklife.trip.domain.TripType;
import com.luislipinski.trucklife.trip.persistence.TripEntity;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class PayrollWorkSplitterTest {
    private static final String LEVEL_1 = "{\"careerLevel\":1}";
    private static final String LEVEL_2 = "{\"careerLevel\":2}";

    private final PayrollWorkSplitter splitter = new PayrollWorkSplitter(new ObjectMapper());

    @Test
    void levelOneWeekKeepsTheWholeSalaryEvenWithoutTrips() {
        PayrollWork work = splitter.split(List.of(new WeekLevel(1, 1)), List.of());

        assertThat(work.salaryShare()).isEqualByComparingTo("1");
        assertThat(work.salariedTrips()).isEmpty();
        assertThat(work.mileageTrips()).isEmpty();
    }

    @Test
    void promotionInTheMiddleOfTheWeekOnlyChangesTheTripsMadeAfterIt() {
        TripEntity before = trip(1, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, LEVEL_1);
        TripEntity after = trip(1, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, LEVEL_2);

        PayrollWork work = splitter.split(List.of(new WeekLevel(1, 2)), List.of(before, after));

        assertThat(work.salariedTrips()).containsExactly(before);
        assertThat(work.mileageTrips()).containsExactly(after);
        assertThat(work.salaryShare()).isEqualByComparingTo("0.6");
    }

    @Test
    void tripThatEndsOnTheWeekendOrNextWeekFillsTheSalaryOfTheWeek() {
        assertThat(splitter.split(List.of(new WeekLevel(1, 2)),
                List.of(trip(1, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY, LEVEL_1))).salaryShare()).isEqualByComparingTo("1");
        assertThat(splitter.split(List.of(new WeekLevel(1, 2)),
                List.of(trip(1, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, LEVEL_1))).salaryShare()).isEqualByComparingTo("1");
    }

    @Test
    void monthlyPeriodAddsTheWeeksClosedBeforeThePromotion() {
        TripEntity first = trip(1, DayOfWeek.MONDAY, DayOfWeek.MONDAY, LEVEL_1);
        TripEntity promotionWeek = trip(3, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, LEVEL_1);
        TripEntity last = trip(4, DayOfWeek.MONDAY, DayOfWeek.MONDAY, LEVEL_2);

        PayrollWork work = splitter.split(
                List.of(new WeekLevel(1, 1), new WeekLevel(2, 1), new WeekLevel(3, 2), new WeekLevel(4, 2)),
                List.of(first, promotionWeek, last));

        assertThat(work.salariedTrips()).containsExactly(first, promotionWeek);
        assertThat(work.mileageTrips()).containsExactly(last);
        assertThat(work.salaryShare()).isEqualByComparingTo("0.6");
    }

    @Test
    void tripsWithoutTheLevelRecordedFollowTheLevelOfTheClosing() {
        for (String snapshot : List.of("{}", "", "{\"careerLevel\":\"?\"}")) {
            PayrollWork work = splitter.split(List.of(new WeekLevel(1, 2)),
                    List.of(trip(1, DayOfWeek.MONDAY, DayOfWeek.MONDAY, snapshot)));

            assertThat(work.mileageTrips()).hasSize(1);
            assertThat(work.salaryShare()).isEqualByComparingTo("0");
        }
        assertThat(splitter.split(List.of(), List.of()).salaryShare()).isEqualByComparingTo("0");
    }

    private TripEntity trip(int week, DayOfWeek departure, DayOfWeek arrival, String baseSnapshot) {
        Instant now = Instant.parse("2027-01-02T12:00:00Z");
        return new TripEntity(UUID.randomUUID(), UUID.randomUUID(), week, departure, LocalTime.of(8, 0), arrival,
                LocalTime.of(12, 0), "Origin", "Employer", "Destination", "Customer", "Cargo",
                TripType.LOADED, TripPaymentCategory.NORMAL, new BigDecimal("100"), 0, null, null, null, null,
                TripSource.MANUAL, "{}", baseSnapshot, now, now);
    }
}
