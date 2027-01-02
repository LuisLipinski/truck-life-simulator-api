package com.luislipinski.trucklife.finance.application;

import com.luislipinski.trucklife.career.persistence.CareerEntity;
import java.math.BigDecimal;

/**
 * Income that lending rules look at. Payroll provides it, so finance does not depend on payroll.
 */
public interface ReferenceIncome {

    /** Gross income of one payroll period: a week for ATS, a month for ETS2. */
    BigDecimal grossPerPeriod(CareerEntity career);
}
