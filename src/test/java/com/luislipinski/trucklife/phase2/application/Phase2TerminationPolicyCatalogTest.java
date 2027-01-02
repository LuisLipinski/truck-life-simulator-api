package com.luislipinski.trucklife.phase2.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.payroll.persistence.PayslipEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class Phase2TerminationPolicyCatalogTest {
    private final Phase2TerminationPolicyCatalog catalog = new Phase2TerminationPolicyCatalog();

    @Test
    void statesThatTreatVacationAsWagesPayTheUnusedPartAfterTaxes() {
        for (String state : List.of("CA", "CO", "IL", "LA", "MT", "NE", "NM")) {
            CareerEntity career = career(CareerGame.ATS, "US", state, "USD");

            var result = catalog.quote(career, 1, List.of(
                    payslip(career.getId(), CareerGame.ATS, 1, null, "1300.00", "325.00", "USD", 1, 1)
            ));

            assertThat(result.items()).as(state).containsExactly(
                    new SettlementItem(SettlementItem.Code.UNUSED_LEAVE, new BigDecimal("50.00"), new BigDecimal("37.50")));
            assertThat(result.amount()).isEqualByComparingTo("37.50");
            assertThat(result.policySource()).contains("justia.com");
        }
    }

    @Test
    void otherStatesLeaveVacationToTheCompanyPolicySoNothingIsOwed() {
        for (String state : List.of("AZ", "AR", "ID", "IA", "KS", "MO", "NV", "OK", "OR", "TX", "UT", "WA", "WY")) {
            CareerEntity career = career(CareerGame.ATS, "US", state, "USD");

            var result = catalog.quote(career, 1, List.of(
                    payslip(career.getId(), CareerGame.ATS, 1, null, "1300.00", "325.00", "USD", 1, 1)
            ));

            assertThat(result.items()).as(state).isEmpty();
            assertThat(result.amount()).isEqualByComparingTo("0.00");
            assertThat(result.policySummary()).contains("Neste estado");
        }
    }

    @Test
    void italyPaysLeaveThirteenthSalaryAndTfrFromTheCurrentEmploymentOnly() {
        CareerEntity career = career(CareerGame.ETS2, "IT", null, "EUR");

        var result = catalog.quote(career, 3, List.of(
                payslip(career.getId(), CareerGame.ETS2, null, 1, "2700.00", "0.00", "EUR", 1, 2),
                payslip(career.getId(), CareerGame.ETS2, null, 2, "2700.00", "0.00", "EUR", 3, 5),
                payslip(career.getId(), CareerGame.ETS2, null, 3, "2700.00", "0.00", "EUR", 6, 9)
        ));

        assertThat(result.items()).containsExactly(
                item(SettlementItem.Code.UNUSED_LEAVE, "415.38"),
                item(SettlementItem.Code.EXTRA_MONTHLY_PAY, "450.00"),
                item(SettlementItem.Code.SEVERANCE_FUND, "400.00"));
        assertThat(result.amount()).isEqualByComparingTo("1265.38");
        assertThat(result.policySource()).contains("lavoro.gov.it");
        assertThat(result.snapshot()).containsEntry("weeksWorked", 7);
    }

    @Test
    void leaveAndProportionalSalariesOnlyCoverTheLastYear() {
        CareerEntity career = career(CareerGame.ETS2, "PT", null, "EUR");

        var result = catalog.quote(career, 1, List.of(
                payslip(career.getId(), CareerGame.ETS2, null, 1, "1200.00", "0.00", "EUR", 1, 4),
                payslip(career.getId(), CareerGame.ETS2, null, 2, "1200.00", "0.00", "EUR", 57, 60)
        ));

        assertThat(result.items()).containsExactly(
                item(SettlementItem.Code.UNUSED_LEAVE, "101.54"),
                item(SettlementItem.Code.EXTRA_MONTHLY_PAY, "200.00"));
    }

    @Test
    void netherlandsAddsHolidayAllowanceAndNordicCountriesPayAShareOfTheSalary() {
        CareerEntity dutch = career(CareerGame.ETS2, "NL", null, "EUR");
        CareerEntity danish = career(CareerGame.ETS2, "DK", null, "DKK");

        assertThat(catalog.quote(dutch, 1, List.of(
                payslip(dutch.getId(), CareerGame.ETS2, null, 1, "2600.00", "0.00", "EUR", 1, 4))).items()).containsExactly(
                item(SettlementItem.Code.UNUSED_LEAVE, "200.00"),
                item(SettlementItem.Code.HOLIDAY_ALLOWANCE, "208.00"));
        assertThat(catalog.quote(danish, 1, List.of(
                payslip(danish.getId(), CareerGame.ETS2, null, 1, "20000.00", "0.00", "DKK", 1, 4))).items()).containsExactly(
                item(SettlementItem.Code.UNUSED_LEAVE, "2500.00"));
    }

    @Test
    void turkeyOnlyOwesLeaveAfterOneYearOfWork() {
        CareerEntity career = career(CareerGame.ETS2, "TR", null, "TRY");
        PayslipEntity firstMonth = payslip(career.getId(), CareerGame.ETS2, null, 1, "30000.00", "0.00", "TRY", 1, 4);

        var beforeOneYear = catalog.quote(career, 1, List.of(firstMonth));
        var afterOneYear = catalog.quote(career, 1, List.of(
                payslip(career.getId(), CareerGame.ETS2, null, 1, "390000.00", "0.00", "TRY", 1, 52)));

        assertThat(beforeOneYear.amount()).isEqualByComparingTo("0.00");
        assertThat(beforeOneYear.policySummary()).contains("um ano");
        assertThat(afterOneYear.amount()).isPositive();
    }

    @Test
    void everyCountryWithPayrollHasAnExitRuleAndNothingIsOwedWithoutPayslips() {
        for (String country : List.of("DE", "GB", "PL", "FR", "NL", "BE", "LU", "CH", "AT", "IT", "PT", "ES", "CZ", "SK", "HU", "DK",
                "NO", "SE", "FI", "EE", "LV", "LT", "RO", "BG", "SI", "HR", "BA", "RS", "ME", "XK", "MK", "AL", "GR")) {
            CareerEntity career = career(CareerGame.ETS2, country, null, "EUR");

            assertThat(catalog.quote(career, 1, List.of()).amount()).as(country).isEqualByComparingTo("0.00");
            var result = catalog.quote(career, 1, List.of(
                    payslip(career.getId(), CareerGame.ETS2, null, 1, "2000.00", "400.00", "EUR", 1, 4)));
            assertThat(result.amount()).as(country).isPositive();
            assertThat(result.policySource()).as(country).startsWith("https://").hasSizeLessThanOrEqualTo(500);
        }
    }

    private SettlementItem item(SettlementItem.Code code, String amount) {
        return new SettlementItem(code, new BigDecimal(amount), new BigDecimal(amount));
    }

    private CareerEntity career(CareerGame game, String country, String state, String currency) {
        Instant now = Instant.parse("2026-11-28T10:00:00Z");
        return new CareerEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                game,
                "Driver",
                "Road Logistics",
                null,
                (short) 1,
                new BigDecimal("10000.00"),
                currency,
                currency,
                new BigDecimal("1.00000000"),
                LocalDate.of(2026, 11, 28),
                state,
                country,
                game == CareerGame.ATS ? "Los Angeles, CA" : "Milano",
                null,
                null,
                "test-v1",
                "Test",
                BigDecimal.ONE.setScale(4),
                BigDecimal.ONE.setScale(4),
                1,
                game == CareerGame.ETS2 ? 1 : null,
                now,
                now
        );
    }

    private PayslipEntity payslip(
            UUID careerId,
            CareerGame game,
            Integer week,
            Integer month,
            String gross,
            String tax,
            String currency,
            int startWeek,
            int endWeek
    ) {
        BigDecimal grossAmount = new BigDecimal(gross);
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        return new PayslipEntity(
                UUID.randomUUID(),
                careerId,
                game,
                week,
                month,
                startWeek,
                endWeek,
                (short) 1,
                currency,
                grossAmount,
                new BigDecimal(tax),
                zero,
                zero,
                grossAmount,
                zero,
                grossAmount,
                zero,
                zero,
                grossAmount,
                zero,
                0,
                0,
                0,
                0,
                "{}",
                Instant.parse("2026-11-28T10:00:00Z")
        );
    }
}
