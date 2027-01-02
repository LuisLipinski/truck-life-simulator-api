package com.luislipinski.trucklife.payroll.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.trip.persistence.TripEntity;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** One ATS week: what the company pays plus what a courier earned alone. The payslip and its preview share it. */
@Component
class AtsWeekCalculator {
    private final PayrollCalculator calculator;
    private final OwnAccountCalculator ownAccountCalculator;
    private final PayrollWorkSplitter workSplitter;

    AtsWeekCalculator(PayrollCalculator calculator, OwnAccountCalculator ownAccountCalculator, PayrollWorkSplitter workSplitter) {
        this.calculator = calculator;
        this.ownAccountCalculator = ownAccountCalculator;
        this.workSplitter = workSplitter;
    }

    Week calculate(CareerEntity career, PayrollCalculator.Context context, List<TripEntity> trips) {
        PayrollCalculator.Calculation company = career.isSelfEmployed()
                ? calculator.withoutEmployer(CareerGame.ATS, context)
                : calculator.calculate(CareerGame.ATS, context, workSplitter.split(
                        List.of(new PayrollWorkSplitter.WeekLevel(career.getCurrentOperationalWeek(), career.getCurrentLevel())),
                        trips.stream().filter(trip -> !trip.isOwnAccount()).toList()));
        return new Week(company, ownAccountCalculator.calculate(context, company.gross(),
                trips.stream().filter(TripEntity::isOwnAccount).toList()));
    }

    record Week(PayrollCalculator.Calculation company, OwnAccountCalculator.Result ownAccount) {
        BigDecimal earned() { return company.deposit().add(ownAccount.net()); }

        BigDecimal totalDistance() { return company.totalDistance().add(ownAccount.distance()); }

        List<PayrollCalculator.Line> lines() {
            List<PayrollCalculator.Line> lines = new ArrayList<>(company.lines());
            lines.addAll(ownAccount.lines());
            return List.copyOf(lines);
        }
    }
}
