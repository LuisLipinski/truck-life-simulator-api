package com.luislipinski.trucklife.career.application;

import com.luislipinski.trucklife.career.persistence.CareerEntity;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** What the company owes a driver who leaves it. Payroll knows the payslips, so it provides the implementation. */
public interface EmployerExitSettlement {

    /**
     * Credits what the current company owes to the career balance and charges the CDL course it paid, when still due.
     *
     * @param eventId career event that records the change of company
     * @return details to keep in the event, empty when nothing is owed
     */
    Map<String, Object> payOnEmployerChange(CareerEntity career, UUID eventId, Instant now);
}
