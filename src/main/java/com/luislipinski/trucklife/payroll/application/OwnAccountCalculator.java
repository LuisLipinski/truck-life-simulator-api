package com.luislipinski.trucklife.payroll.application;

import com.luislipinski.trucklife.career.domain.CourierPolicy;
import com.luislipinski.trucklife.payroll.domain.PayslipLineType;
import com.luislipinski.trucklife.trip.persistence.TripEntity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** What a courier keeps from the deliveries made on their own account: paid by the mile, less the car and the taxes. */
@Component
public class OwnAccountCalculator {
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private final PayrollCalculator payrollCalculator;

    public OwnAccountCalculator(PayrollCalculator payrollCalculator) {
        this.payrollCalculator = payrollCalculator;
    }

    /** @param wages gross salary of the same week, which already uses the lower income tax brackets */
    public Result calculate(PayrollCalculator.Context context, BigDecimal wages, List<TripEntity> deliveries) {
        if (deliveries.isEmpty()) return Result.NONE;
        BigDecimal distance = money(deliveries.stream().map(TripEntity::getOfficialDistance)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal rate = CourierPolicy.OWN_RATE_PER_MILE_USD.multiply(context.exchangeRate());
        BigDecimal costRate = CourierPolicy.CAR_COST_PER_MILE_USD.multiply(context.exchangeRate());
        BigDecimal income = money(distance.multiply(rate));
        BigDecimal cost = money(distance.multiply(costRate));
        BigDecimal profit = income.subtract(cost);
        BigDecimal selfEmploymentTax = money(profit.multiply(CourierPolicy.SELF_EMPLOYMENT_TAX_BASE)
                .multiply(CourierPolicy.SELF_EMPLOYMENT_TAX));
        // Half of the self-employment tax is deductible before the income tax.
        BigDecimal taxableProfit = profit.subtract(selfEmploymentTax.multiply(HALF));
        BigDecimal incomeTax = money(payrollCalculator.atsIncomeTax(context, wages.add(taxableProfit))
                .subtract(payrollCalculator.atsIncomeTax(context, wages)).max(BigDecimal.ZERO));

        List<PayrollCalculator.Line> lines = new ArrayList<>();
        lines.add(new PayrollCalculator.Line("OWN_DELIVERIES", "Own deliveries", PayslipLineType.EARNING, income,
                distance, rate4(rate)));
        lines.add(new PayrollCalculator.Line("OWN_CAR_COST", "Own car cost", PayslipLineType.DEDUCTION, cost,
                distance, rate4(costRate)));
        lines.add(new PayrollCalculator.Line("SELF_EMPLOYMENT_TAX", "Self-employment tax", PayslipLineType.DEDUCTION,
                selfEmploymentTax, null, null));
        if (incomeTax.signum() > 0) {
            lines.add(new PayrollCalculator.Line("OWN_INCOME_TAX", "Income tax on own deliveries", PayslipLineType.DEDUCTION,
                    incomeTax, null, null));
        }
        return new Result(distance, income, cost, selfEmploymentTax.add(incomeTax), List.copyOf(lines));
    }

    private static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    private static BigDecimal rate4(BigDecimal value) { return value.setScale(4, RoundingMode.HALF_UP); }

    public record Result(BigDecimal distance, BigDecimal income, BigDecimal cost, BigDecimal tax,
                         List<PayrollCalculator.Line> lines) {
        static final Result NONE = new Result(money(BigDecimal.ZERO), money(BigDecimal.ZERO), money(BigDecimal.ZERO),
                money(BigDecimal.ZERO), List.of());

        public BigDecimal net() { return income.subtract(cost).subtract(tax); }
    }
}
