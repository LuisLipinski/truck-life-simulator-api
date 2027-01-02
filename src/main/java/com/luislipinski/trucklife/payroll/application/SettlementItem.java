package com.luislipinski.trucklife.payroll.application;

import java.math.BigDecimal;

/**
 * One part of what the company owes when the employment ends.
 *
 * @param grossAmount value before taxes
 * @param amount      value credited to the career balance
 */
public record SettlementItem(Code code, BigDecimal grossAmount, BigDecimal amount) {
    public enum Code { UNUSED_LEAVE, EXTRA_MONTHLY_PAY, HOLIDAY_ALLOWANCE, SEVERANCE_FUND }
}
