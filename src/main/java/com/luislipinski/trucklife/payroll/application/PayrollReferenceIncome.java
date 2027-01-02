package com.luislipinski.trucklife.payroll.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.domain.CourierPolicy;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.finance.application.ReferenceIncome;
import com.luislipinski.trucklife.payroll.persistence.PayslipEntity;
import com.luislipinski.trucklife.payroll.persistence.PayslipRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Gross income a lender would consider for a career: weekly for ATS and monthly for ETS2.
 */
@Component
class PayrollReferenceIncome implements ReferenceIncome {

    private static final int RECENT_PAYSLIPS = 4;

    private final PayslipRepository payslipRepository;

    PayrollReferenceIncome(PayslipRepository payslipRepository) {
        this.payslipRepository = payslipRepository;
    }

    /**
     * Average gross of the most recent payslips, including the profit of own deliveries, or the entry-level salary of the home base before the first payslip.
     */
    @Override
    public BigDecimal grossPerPeriod(CareerEntity career) {
        List<PayslipEntity> recent = payslipRepository
                .findAllByCareerIdOrderByGeneratedAtDescIdDesc(career.getId()).stream()
                .limit(RECENT_PAYSLIPS)
                .toList();
        if (recent.isEmpty()) return entryLevelGross(career);
        return recent.stream()
                .map(payslip -> payslip.getGrossAmount().add(payslip.getOwnAccountIncome()).subtract(payslip.getOwnAccountCost()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(recent.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal entryLevelGross(CareerEntity career) {
        if (career.isSelfEmployed()) return BigDecimal.ZERO.setScale(2);
        BigDecimal base = BigDecimal.ZERO;
        if (career.getGame() == CareerGame.ATS) {
            PayrollPolicyCatalog.StatePolicy policy = PayrollPolicyCatalog.ats(career.getStateCode());
            if (policy != null) base = policy.weeklyGross();
            if (CourierPolicy.isCourier(career.getCurrentPhase())) base = base.multiply(CourierPolicy.SALARY_SHARE);
        } else {
            PayrollPolicyCatalog.CountryPolicy policy = PayrollPolicyCatalog.ets2(career.getCountryCode());
            if (policy != null) base = policy.level1Gross();
        }
        return base
                .multiply(orOne(career.getCitySalaryFactor()))
                .multiply(orOne(career.getExchangeRate()))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal orOne(BigDecimal value) {
        return value == null ? BigDecimal.ONE : value;
    }
}
