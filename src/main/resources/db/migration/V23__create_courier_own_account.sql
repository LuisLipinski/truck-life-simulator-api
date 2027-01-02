-- Phase 0: a courier may own a car, deliver on their own account and leave the company.
ALTER TABLE career_vehicles
    ADD COLUMN vehicle_kind VARCHAR(10) NOT NULL DEFAULT 'TRUCK',
    ADD CONSTRAINT chk_career_vehicles_kind CHECK (vehicle_kind IN ('TRUCK', 'CAR'));

DROP INDEX uq_career_vehicles_active;
CREATE UNIQUE INDEX uq_career_vehicles_active
    ON career_vehicles (career_id, vehicle_kind)
    WHERE status = 'ACTIVE';

ALTER TABLE careers
    ADD COLUMN self_employed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT chk_careers_self_employed CHECK (NOT self_employed OR current_phase = 0);

ALTER TABLE trips
    ADD COLUMN own_account BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT chk_trips_own_account CHECK (NOT own_account OR career_phase = 0);

ALTER TABLE payslips
    ADD COLUMN own_account_income NUMERIC(14,2) NOT NULL DEFAULT 0,
    ADD COLUMN own_account_cost NUMERIC(14,2) NOT NULL DEFAULT 0,
    ADD COLUMN own_account_tax NUMERIC(14,2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_payslips_own_account CHECK (
        own_account_income >= 0 AND own_account_cost >= 0 AND own_account_tax >= 0
        AND own_account_income >= own_account_cost + own_account_tax
    );
