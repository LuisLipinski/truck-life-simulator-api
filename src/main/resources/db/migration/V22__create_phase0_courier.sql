-- Phase 0 (ATS only): the driver starts as a courier and becomes a trucker after obtaining the CDL.
ALTER TABLE careers
    DROP CONSTRAINT chk_careers_current_phase,
    ADD CONSTRAINT chk_careers_current_phase CHECK (current_phase BETWEEN 0 AND 3),
    ADD COLUMN starting_phase SMALLINT NOT NULL DEFAULT 1,
    ADD COLUMN cdl_sponsorship_debt NUMERIC(14,2),
    ADD CONSTRAINT chk_careers_starting_phase CHECK (starting_phase IN (0, 1)),
    ADD CONSTRAINT chk_careers_phase0_game CHECK (starting_phase = 1 OR game_id = 'ATS'),
    ADD CONSTRAINT chk_careers_phase0_start CHECK (current_phase >= starting_phase),
    ADD CONSTRAINT chk_careers_cdl_sponsorship_debt CHECK (cdl_sponsorship_debt IS NULL OR cdl_sponsorship_debt > 0);

ALTER TABLE trips
    ADD COLUMN career_phase SMALLINT NOT NULL DEFAULT 1,
    ADD COLUMN courier_cargo VARCHAR(20),
    ADD COLUMN customer_rating SMALLINT,
    ADD CONSTRAINT chk_trips_career_phase CHECK (career_phase IN (0, 1)),
    ADD CONSTRAINT chk_trips_courier_cargo CHECK (
        courier_cargo IS NULL OR courier_cargo IN ('PACKAGE', 'DOCUMENTS', 'DEALER_CAR')
    ),
    ADD CONSTRAINT chk_trips_customer_rating CHECK (customer_rating IS NULL OR customer_rating BETWEEN 1 AND 5),
    ADD CONSTRAINT chk_trips_delivery CHECK (
        (career_phase = 0 AND courier_cargo IS NOT NULL AND customer_rating IS NOT NULL)
        OR (career_phase = 1 AND courier_cargo IS NULL AND customer_rating IS NULL)
    );
