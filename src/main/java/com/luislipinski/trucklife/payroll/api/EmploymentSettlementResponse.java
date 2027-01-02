package com.luislipinski.trucklife.payroll.api;

import com.luislipinski.trucklife.payroll.application.EmploymentSettlementService;
import com.luislipinski.trucklife.payroll.application.SettlementItem;
import java.math.BigDecimal;
import java.util.List;

public record EmploymentSettlementResponse(
        String companyName,
        BigDecimal amount,
        String currency,
        List<SettlementItem> items,
        String policyVersion,
        String policySource,
        String policySummary
) {
    static EmploymentSettlementResponse from(EmploymentSettlementService.Quote quote) {
        var settlement = quote.settlement();
        return new EmploymentSettlementResponse(quote.companyName(), settlement.amount(), quote.currency(), settlement.items(),
                settlement.policyVersion(), settlement.policySource(), settlement.policySummary());
    }
}
