package com.luislipinski.trucklife.vehicle.application;

import com.luislipinski.trucklife.trip.application.OwnCarLookup;
import com.luislipinski.trucklife.vehicle.domain.VehicleKind;
import com.luislipinski.trucklife.vehicle.domain.VehicleStatus;
import com.luislipinski.trucklife.vehicle.persistence.CareerVehicleRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class CareerCarLookup implements OwnCarLookup {
    private final CareerVehicleRepository vehicleRepository;

    CareerCarLookup(CareerVehicleRepository vehicleRepository) {
        this.vehicleRepository = vehicleRepository;
    }

    @Override
    public boolean hasOwnCar(UUID careerId) {
        return vehicleRepository.existsByCareerIdAndKindAndStatus(careerId, VehicleKind.CAR, VehicleStatus.ACTIVE);
    }
}
