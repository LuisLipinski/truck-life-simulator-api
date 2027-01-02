package com.luislipinski.trucklife.vehicle.persistence;

import com.luislipinski.trucklife.vehicle.domain.VehicleKind;
import com.luislipinski.trucklife.vehicle.domain.VehicleStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CareerVehicleRepository extends JpaRepository<CareerVehicleEntity, UUID> {
    List<CareerVehicleEntity> findAllByCareerIdOrderByCreatedAtAscIdAsc(UUID careerId);
    Optional<CareerVehicleEntity> findByAcquisitionOperationId(UUID acquisitionOperationId);
    boolean existsByCareerIdAndKindAndStatus(UUID careerId, VehicleKind kind, VehicleStatus status);
}
