package com.luislipinski.trucklife.payroll.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * What a driver who resigns is owed in each jurisdiction, besides the regular payslips.
 * Leave is the statutory minimum for a five-day week; the game has no time off, so it is always unused.
 */
final class EmploymentExitRules {
    private static final String US_SURVEY =
            "https://www.justia.com/employment/employment-laws-50-state-surveys/vacation-time-laws-for-employees-50-state-survey/";
    private static final String EU_LEAVE = "https://fra.europa.eu/en/caselaw-reference/cjeu-case-c-23320-judgment";
    private static final String LEAVE_GUIDE =
            "https://support.remote.com/hc/en-us/articles/48312016005901-Guide-annual-leave-by-country";
    private static final String EXTRA_PAY_GUIDE = "https://boundlesshq.com/blog/14-installment-salary-system/";

    /** States where earned vacation is wages and has to be paid when the driver leaves. */
    private static final Set<String> STATES_THAT_PAY_VACATION = Set.of("CA", "CO", "IL", "LA", "MT", "NE", "NM");
    /** No state requires vacation to be granted, so the company is assumed to offer two weeks a year. */
    private static final BigDecimal US_VACATION_WEEKS = decimal("2");

    private static final Rule FOUR_WEEKS_EU = leave("4", EU_LEAVE);
    private static final Rule FOUR_WEEKS = leave("4", LEAVE_GUIDE);
    private static final Map<String, Rule> COUNTRIES = Map.ofEntries(
            Map.entry("AT", leave("5", EU_LEAVE)),
            Map.entry("BE", FOUR_WEEKS_EU),
            Map.entry("BG", FOUR_WEEKS_EU),
            Map.entry("CZ", FOUR_WEEKS_EU),
            Map.entry("DE", FOUR_WEEKS_EU),
            Map.entry("DK", leaveAsShareOfPay("0.125", "https://lifeindenmark.borger.dk/holiday-allowance")),
            Map.entry("EE", FOUR_WEEKS_EU),
            Map.entry("ES", leave("4.2857", EXTRA_PAY_GUIDE).withExtraMonths(2)),
            Map.entry("FI", leave("5", EU_LEAVE)),
            Map.entry("FR", leave("5", EU_LEAVE)),
            Map.entry("GR", leave("4", EXTRA_PAY_GUIDE).withExtraMonths(2)),
            Map.entry("HR", FOUR_WEEKS_EU),
            Map.entry("HU", FOUR_WEEKS_EU),
            Map.entry("IT", leave("4", "https://www.lavoro.gov.it/temi-e-priorita-rapporti-di-lavoro-e-relazioni-industriali/focus/disciplina-del-rapporto-di-lavoro-triennio-2020-2022")
                    .withExtraMonths(1).withSeveranceFund()),
            Map.entry("LT", FOUR_WEEKS_EU),
            Map.entry("LU", leave("5.2", EU_LEAVE)),
            Map.entry("LV", FOUR_WEEKS_EU),
            Map.entry("NL", leave("4", "https://business.gov.nl/regulations/holiday-allowance/").withHolidayAllowance("0.08")),
            Map.entry("PL", FOUR_WEEKS_EU),
            Map.entry("PT", leave("4.4", EXTRA_PAY_GUIDE).withExtraMonths(2)),
            Map.entry("RO", FOUR_WEEKS_EU),
            Map.entry("SE", leave("5", EU_LEAVE)),
            Map.entry("SI", FOUR_WEEKS_EU),
            Map.entry("SK", FOUR_WEEKS_EU),
            Map.entry("NO", leaveAsShareOfPay("0.102", "https://www.arbeidstilsynet.no/en/working-conditions/holiday/holiday-pay/")),
            Map.entry("GB", leave("5.6", "https://www.gov.uk/holiday-entitlement-rights")),
            Map.entry("CH", FOUR_WEEKS),
            Map.entry("AL", FOUR_WEEKS),
            Map.entry("BA", FOUR_WEEKS),
            Map.entry("ME", FOUR_WEEKS),
            Map.entry("MK", FOUR_WEEKS),
            Map.entry("RS", FOUR_WEEKS),
            Map.entry("XK", FOUR_WEEKS),
            // Fourteen working days in a six-day week, and only after one full year of service.
            Map.entry("TR", leave("2.3333", "https://www.cottgroup.com/tr/blog/item/details-regarding-the-annual-leave").afterWeeks(52))
    );
    private static final Rule NOTHING_DUE = leave("0", US_SURVEY);

    private EmploymentExitRules() {}

    static Rule forCareer(CareerGame game, String countryCode, String stateCode) {
        if (game == CareerGame.ATS) {
            return STATES_THAT_PAY_VACATION.contains(stateCode)
                    ? new Rule(US_VACATION_WEEKS, null, 0, null, false, 0, US_SURVEY)
                    : NOTHING_DUE;
        }
        return COUNTRIES.getOrDefault(countryCode, leave("0", LEAVE_GUIDE));
    }

    private static Rule leave(String weeksPerYear, String source) {
        return new Rule(decimal(weeksPerYear), null, 0, null, false, 0, source);
    }

    private static Rule leaveAsShareOfPay(String share, String source) {
        return new Rule(BigDecimal.ZERO, decimal(share), 0, null, false, 0, source);
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    /**
     * @param leaveWeeksPerYear    unused leave, in weeks of pay per year of work
     * @param leaveShareOfPay      unused leave set by law as a share of the pay, instead of weeks
     * @param extraMonthsPerYear   13th and 14th salaries owed proportionally
     * @param holidayAllowance     share of the pay owed on top of the leave
     * @param severanceFund        whether the Italian TFR applies
     * @param minimumWeeks         weeks of work before any leave is earned
     */
    record Rule(BigDecimal leaveWeeksPerYear, BigDecimal leaveShareOfPay, int extraMonthsPerYear,
                BigDecimal holidayAllowance, boolean severanceFund, int minimumWeeks, String source) {
        Rule withExtraMonths(int months) {
            return new Rule(leaveWeeksPerYear, leaveShareOfPay, months, holidayAllowance, severanceFund, minimumWeeks, source);
        }

        Rule withHolidayAllowance(String share) {
            return new Rule(leaveWeeksPerYear, leaveShareOfPay, extraMonthsPerYear, decimal(share), severanceFund, minimumWeeks, source);
        }

        Rule withSeveranceFund() {
            return new Rule(leaveWeeksPerYear, leaveShareOfPay, extraMonthsPerYear, holidayAllowance, true, minimumWeeks, source);
        }

        Rule afterWeeks(int weeks) {
            return new Rule(leaveWeeksPerYear, leaveShareOfPay, extraMonthsPerYear, holidayAllowance, severanceFund, weeks, source);
        }
    }
}
