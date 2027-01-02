package com.luislipinski.trucklife.payroll.application;

import com.luislipinski.trucklife.trip.persistence.TripEntity;
import java.math.BigDecimal;
import java.util.List;

/**
 * Trips of a payroll period split by how they are paid: the fixed Level 1 salary or the rate per distance.
 *
 * @param salaryShare part of the period salary earned at Level 1, from 0 to 1
 */
public record PayrollWork(List<TripEntity> salariedTrips, List<TripEntity> mileageTrips, BigDecimal salaryShare) {
    public PayrollWork {
        salariedTrips = List.copyOf(salariedTrips);
        mileageTrips = List.copyOf(mileageTrips);
    }
}
