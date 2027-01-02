package com.luislipinski.trucklife.payroll.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.trip.domain.CourierCargo;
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

class OwnAccountCalculatorTest {
    private final PayrollCalculator payrollCalculator = new PayrollCalculator();
    private final OwnAccountCalculator calculator = new OwnAccountCalculator(payrollCalculator);

    @Test
    void takesTheCarAndTheTaxesFromWhatTheClientPays() {
        var result = calculator.calculate(context("TX", "1"), new BigDecimal("739.20"), List.of(delivery("70"), delivery("50")));
        assertThat(result.distance()).isEqualByComparingTo("120.00");
        assertThat(result.income()).isEqualByComparingTo("168.00");
        assertThat(result.cost()).isEqualByComparingTo("91.80");
        assertThat(result.tax()).isEqualByComparingTo("19.27");
        assertThat(result.net()).isEqualByComparingTo("56.93");
        assertThat(result.lines()).extracting(PayrollCalculator.Line::code)
                .containsExactly("OWN_DELIVERIES", "OWN_CAR_COST", "SELF_EMPLOYMENT_TAX", "OWN_INCOME_TAX");
    }

    @Test
    void lowEarningsWithoutASalaryOweOnlyTheSelfEmploymentTax() {
        var result = calculator.calculate(context("TX", "1"), BigDecimal.ZERO, List.of(delivery("120")));
        assertThat(result.tax()).isEqualByComparingTo("10.77");
        assertThat(result.lines()).extracting(PayrollCalculator.Line::code).doesNotContain("OWN_INCOME_TAX");
    }

    @Test
    void usesTheCareerCurrencyAndTheStateIncomeTax() {
        var texas = calculator.calculate(context("TX", "1"), new BigDecimal("900"), List.of(delivery("300")));
        var california = calculator.calculate(context("CA", "1"), new BigDecimal("900"), List.of(delivery("300")));
        assertThat(california.tax()).isGreaterThan(texas.tax());
        assertThat(calculator.calculate(context("TX", "5"), BigDecimal.ZERO, List.of(delivery("120"))).income())
                .isEqualByComparingTo("840.00");
    }

    @Test
    void paysNothingWithoutDeliveriesOrCompany() {
        assertThat(calculator.calculate(context("TX", "1"), new BigDecimal("739.20"), List.of()).net()).isZero();
        var idle = payrollCalculator.withoutEmployer(CareerGame.ATS, context("TX", "1"));
        assertThat(idle.gross()).isZero();
        assertThat(idle.deposit()).isZero();
        assertThat(idle.lines()).isEmpty();
    }

    private PayrollCalculator.Context context(String state, String exchangeRate) {
        return new PayrollCalculator.Context((short) 1, state, "", "USD", "USD", new BigDecimal(exchangeRate),
                BigDecimal.ONE, null, null, null, null, (short) 0);
    }

    private TripEntity delivery(String distance) {
        Instant now = Instant.parse("2027-01-02T12:00:00Z");
        TripEntity trip = new TripEntity(UUID.randomUUID(), UUID.randomUUID(), 1, DayOfWeek.SATURDAY, LocalTime.of(8, 0),
                DayOfWeek.SATURDAY, LocalTime.of(14, 0), "Dallas, TX", null, "Austin, TX", null, null, TripType.LOADED,
                TripPaymentCategory.NORMAL, new BigDecimal(distance), null, null, null, null, null, TripSource.MANUAL,
                "{}", "{}", now, now);
        trip.registerDelivery(CourierCargo.PACKAGE, (short) 5, true);
        return trip;
    }
}
