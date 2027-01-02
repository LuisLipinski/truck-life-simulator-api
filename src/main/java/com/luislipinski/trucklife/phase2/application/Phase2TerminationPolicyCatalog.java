package com.luislipinski.trucklife.phase2.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.payroll.persistence.PayslipEntity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * What the company owes a driver who resigns to run with an owned truck, following the home base rules.
 * Resigning does not give right to severance for dismissal; unused leave and proportional salaries are still owed.
 */
@Component
public class Phase2TerminationPolicyCatalog {
    private static final String POLICY_VERSION = "phase2-voluntary-exit-2027-v2";
    private static final int WEEKS_PER_YEAR = 52;
    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);
    private static final BigDecimal SEVERANCE_FUND_DIVISOR = new BigDecimal("13.5");
    private static final int RATIO_SCALE = 10;

    public Settlement quote(
            CareerEntity career,
            int employmentStartOperationalWeek,
            List<PayslipEntity> payslips
    ) {
        EmploymentExitRules.Rule rule = EmploymentExitRules.forCareer(
                career.getGame(), normalize(career.getCountryCode()), normalize(career.getStateCode()));
        List<PayslipEntity> employment = payslips.stream()
                .filter(payslip -> payslip.getEndOperationalWeek() >= employmentStartOperationalWeek)
                .toList();
        int weeksWorked = weeksWorked(employment);
        int lastWeek = employment.stream().mapToInt(PayslipEntity::getEndOperationalWeek).max().orElse(0);
        // Leave and proportional salaries are settled every year, so only the last one is still open.
        List<PayslipEntity> lastYear = employment.stream()
                .filter(payslip -> payslip.getEndOperationalWeek() > lastWeek - WEEKS_PER_YEAR)
                .toList();
        BigDecimal yearGross = gross(lastYear);
        BigDecimal netRatio = netRatio(lastYear, yearGross);

        List<SettlementItem> items = new ArrayList<>();
        if (weeksWorked >= rule.minimumWeeks()) {
            BigDecimal leaveShare = rule.leaveShareOfPay() != null
                    ? rule.leaveShareOfPay()
                    : rule.leaveWeeksPerYear().divide(BigDecimal.valueOf(WEEKS_PER_YEAR), RATIO_SCALE, RoundingMode.HALF_UP);
            addTaxed(items, SettlementItem.Code.UNUSED_LEAVE, yearGross.multiply(leaveShare), netRatio);
        }
        if (rule.extraMonthsPerYear() > 0) {
            BigDecimal extraShare = BigDecimal.valueOf(rule.extraMonthsPerYear())
                    .divide(MONTHS_PER_YEAR, RATIO_SCALE, RoundingMode.HALF_UP);
            addTaxed(items, SettlementItem.Code.EXTRA_MONTHLY_PAY, yearGross.multiply(extraShare), netRatio);
        }
        if (rule.holidayAllowance() != null) {
            addTaxed(items, SettlementItem.Code.HOLIDAY_ALLOWANCE, yearGross.multiply(rule.holidayAllowance()), netRatio);
        }
        if (rule.severanceFund()) {
            BigDecimal fund = gross(employment).divide(SEVERANCE_FUND_DIVISOR, 2, RoundingMode.HALF_UP);
            if (fund.signum() > 0) items.add(new SettlementItem(SettlementItem.Code.SEVERANCE_FUND, fund, fund));
        }

        BigDecimal amount = items.stream().map(SettlementItem::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new Settlement(amount, POLICY_VERSION, rule.source(), summary(career, rule, weeksWorked),
                snapshot(career, rule, weeksWorked, yearGross, netRatio, items), List.copyOf(items));
    }

    private void addTaxed(List<SettlementItem> items, SettlementItem.Code code, BigDecimal value, BigDecimal netRatio) {
        BigDecimal grossAmount = value.setScale(2, RoundingMode.HALF_UP);
        if (grossAmount.signum() <= 0) return;
        items.add(new SettlementItem(code, grossAmount, grossAmount.multiply(netRatio).setScale(2, RoundingMode.HALF_UP)));
    }

    private BigDecimal gross(List<PayslipEntity> payslips) {
        return payslips.stream().map(PayslipEntity::getGrossAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    /** The settlement is taxed in the same proportion as the payslips it comes from. */
    private BigDecimal netRatio(List<PayslipEntity> payslips, BigDecimal gross) {
        if (gross.signum() <= 0) return BigDecimal.ONE;
        BigDecimal taxes = payslips.stream().map(PayslipEntity::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return BigDecimal.ONE.subtract(taxes.divide(gross, RATIO_SCALE, RoundingMode.HALF_UP)).max(BigDecimal.ZERO);
    }

    private int weeksWorked(List<PayslipEntity> payslips) {
        return payslips.stream()
                .mapToInt(payslip -> payslip.getEndOperationalWeek() - payslip.getStartOperationalWeek() + 1)
                .sum();
    }

    private String summary(CareerEntity career, EmploymentExitRules.Rule rule, int weeksWorked) {
        if (career.getGame() == CareerGame.ATS) {
            return rule.leaveWeeksPerYear().signum() > 0
                    ? "Este estado trata as férias acumuladas como salário: elas são pagas mesmo em um pedido de demissão. O simulador considera duas semanas de férias por ano."
                    : "Neste estado, as férias acumuladas só são pagas quando a empresa promete isso. O simulador considera que ela não promete.";
        }
        if (weeksWorked < rule.minimumWeeks()) {
            return "Neste país, as férias só passam a ser devidas depois de um ano de trabalho.";
        }
        return "Quem pede demissão não recebe indenização, mas recebe as férias não tiradas e os salários proporcionais previstos no país.";
    }

    private Map<String, Object> snapshot(CareerEntity career, EmploymentExitRules.Rule rule, int weeksWorked,
                                         BigDecimal yearGross, BigDecimal netRatio, List<SettlementItem> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("policyVersion", POLICY_VERSION);
        snapshot.put("terminationReason", "VOLUNTARY_PHASE2_TRANSITION");
        snapshot.put("noticeAssumption", "NOTICE_SATISFIED_OR_MUTUAL_RELEASE");
        snapshot.put("game", career.getGame().name());
        snapshot.put("countryCode", career.getCountryCode());
        snapshot.put("stateCode", career.getStateCode());
        snapshot.put("weeksWorked", weeksWorked);
        snapshot.put("lastYearGross", yearGross);
        snapshot.put("netRatio", netRatio.setScale(4, RoundingMode.HALF_UP));
        snapshot.put("leaveWeeksPerYear", rule.leaveWeeksPerYear());
        snapshot.put("leaveShareOfPay", rule.leaveShareOfPay());
        snapshot.put("extraMonthsPerYear", rule.extraMonthsPerYear());
        snapshot.put("holidayAllowance", rule.holidayAllowance());
        snapshot.put("severanceFund", rule.severanceFund());
        snapshot.put("ordinaryPayrollExcluded", true);
        snapshot.put("items", items);
        return snapshot;
    }

    private String normalize(String value) {
        return value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
    }

    public record Settlement(
            BigDecimal amount,
            String policyVersion,
            String policySource,
            String policySummary,
            Map<String, Object> snapshot,
            List<SettlementItem> items
    ) {}
}
