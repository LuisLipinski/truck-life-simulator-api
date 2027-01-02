package com.luislipinski.trucklife.phase0.application;

import com.luislipinski.trucklife.career.application.EmployerExitSettlement;
import com.luislipinski.trucklife.career.domain.CareerEventType;
import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.domain.CourierPolicy;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.career.persistence.CareerEventEntity;
import com.luislipinski.trucklife.career.persistence.CareerEventRepository;
import com.luislipinski.trucklife.career.persistence.CareerRepository;
import com.luislipinski.trucklife.ledger.application.LedgerEntryDraft;
import com.luislipinski.trucklife.ledger.application.LedgerWriter;
import com.luislipinski.trucklife.ledger.domain.LedgerEntryType;
import com.luislipinski.trucklife.ledger.domain.LedgerSourceType;
import com.luislipinski.trucklife.phase0.domain.CdlFunding;
import com.luislipinski.trucklife.shared.error.ApiProblemException;
import com.luislipinski.trucklife.shared.error.ResourceNotFoundException;
import com.luislipinski.trucklife.trip.persistence.TripRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Turns a courier into a Level 1 trucker. */
@Service
public class CdlService implements CdlOperations {
    private static final int LEDGER_ENTRY_ORDER = 17;
    private static final int MAX_COMPANY_LENGTH = 160;

    private final CareerRepository careerRepository;
    private final CareerEventRepository eventRepository;
    private final TripRepository tripRepository;
    private final EmployerExitSettlement exitSettlement;
    private final LedgerWriter ledgerWriter;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public CdlService(CareerRepository careerRepository, CareerEventRepository eventRepository,
                      TripRepository tripRepository, EmployerExitSettlement exitSettlement,
                      LedgerWriter ledgerWriter, ObjectMapper objectMapper, Clock clock) {
        this.careerRepository = careerRepository;
        this.eventRepository = eventRepository;
        this.tripRepository = tripRepository;
        this.exitSettlement = exitSettlement;
        this.ledgerWriter = ledgerWriter;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Status status(UUID userId, CareerGame game, UUID careerId) {
        CareerEntity career = careerRepository.findByIdAndUserIdAndGame(careerId, userId, game)
                .orElseThrow(() -> new ResourceNotFoundException("CAREER_NOT_FOUND", "The requested career does not exist"));
        return status(career);
    }

    @Override
    @Transactional
    public Status obtain(UUID userId, CareerGame game, UUID careerId, ObtainCommand command) {
        CareerEntity career = careerRepository.findForUpdateByIdAndUserIdAndGame(careerId, userId, game)
                .orElseThrow(() -> new ResourceNotFoundException("CAREER_NOT_FOUND", "The requested career does not exist"));
        if (!CourierPolicy.isCourier(career.getCurrentPhase())) {
            throw conflict("PHASE0_COMPLETED", "Phase 0 completed", "This driver already has the CDL");
        }
        String carrierName = carrierName(career, command.carrierName());
        BigDecimal balance = career.getBalance().setScale(2, RoundingMode.UNNECESSARY);
        if (command.expectedOperationalWeek() != career.getCurrentOperationalWeek()
                || balance.compareTo(command.expectedBalance()) != 0) {
            throw conflict("PHASE0_CAREER_CHANGED", "Career changed",
                    "The expected week or balance no longer matches the career");
        }
        Status status = status(career);
        if (status.weekOpen()) {
            throw conflict("PHASE0_WEEK_OPEN", "Week still open",
                    "Generate the payslip of the current week before obtaining the CDL");
        }
        boolean sponsored = command.funding() == CdlFunding.CARRIER;
        if (sponsored && !status.sponsorshipAvailable()) {
            throw conflict("PHASE0_SPONSORSHIP_UNAVAILABLE", "Sponsorship unavailable",
                    "A carrier pays the school only after the required deliveries and customer rating");
        }
        if (!sponsored && balance.compareTo(status.schoolPrice()) < 0) {
            throw conflict("PHASE0_BALANCE_INSUFFICIENT", "Insufficient career balance",
                    "The career balance does not cover the CDL school");
        }

        Instant now = clock.instant();
        String previousCompany = career.getCompanyName();
        if (!sponsored) paySchool(career, status, now);
        UUID eventId = UUID.randomUUID();
        Map<String, Object> settlement = exitSettlement.payOnEmployerChange(career, eventId, now);
        career.obtainCdl(carrierName, sponsored ? status.schoolPrice() : null, now);

        Map<String, Object> company = new LinkedHashMap<>();
        company.put("previous", previousCompany == null ? "" : previousCompany);
        company.put("next", carrierName);
        Map<String, Object> cdl = new LinkedHashMap<>();
        cdl.put("funding", command.funding().name());
        cdl.put("schoolPrice", status.schoolPrice());
        cdl.put("currency", career.getDisplayCurrency());
        cdl.put("deliveries", status.deliveries());
        cdl.put("averageRating", status.averageRating());
        cdl.put("policyVersion", CourierPolicy.VERSION);
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("company", company);
        if (!settlement.isEmpty()) changes.put("settlement", settlement);
        changes.put("cdl", cdl);
        careerRepository.flush();
        eventRepository.saveAndFlush(new CareerEventEntity(eventId, career.getId(), CareerEventType.EMPLOYER_CHANGED,
                career.getCurrentOperationalWeek(), command.effectiveDay(), now, json(changes)));
        return status(career);
    }

    private void paySchool(CareerEntity career, Status status, Instant now) {
        BigDecimal price = status.schoolPrice();
        BigDecimal balance = status.balance();
        ledgerWriter.ensureOpeningBalance(career.getId(), balance, career.getDisplayCurrency(), null, career.getCreatedAt());
        ledgerWriter.record(new LedgerEntryDraft(
                career.getId(), LedgerEntryType.BALANCE_ADJUSTMENT, LedgerSourceType.BALANCE_ADJUSTMENT, UUID.randomUUID(),
                LEDGER_ENTRY_ORDER, career.getCurrentOperationalWeek(), null, price.negate(), price.negate(),
                BigDecimal.ZERO.setScale(2), balance, balance.subtract(price), null, null, career.getDisplayCurrency(),
                "Curso de CDL", Map.of("policyVersion", CourierPolicy.VERSION), now));
        career.debitBalance(price, now);
    }

    private Status status(CareerEntity career) {
        List<Short> ratings = tripRepository.findDeliveryRatingsByCareerId(career.getId());
        BigDecimal average = CourierPolicy.averageRating(ratings);
        boolean courier = CourierPolicy.isCourier(career.getCurrentPhase());
        return new Status(
                career.getId(), career.getCurrentPhase(), career.getCompanyName(),
                career.getBalance().setScale(2, RoundingMode.UNNECESSARY), career.getDisplayCurrency(),
                CourierPolicy.cdlSchoolPrice(career.getExchangeRate()), ratings.size(), average,
                CourierPolicy.SPONSORSHIP_MINIMUM_DELIVERIES, CourierPolicy.SPONSORSHIP_MINIMUM_RATING,
                courier && CourierPolicy.earnsSponsorship(ratings.size(), average),
                courier && tripRepository.existsByCareerIdAndOperationalWeek(career.getId(), career.getCurrentOperationalWeek()),
                career.getCdlSponsorshipDebt(), CourierPolicy.VERSION);
    }

    private String carrierName(CareerEntity career, String value) {
        String name = value == null ? "" : value.strip();
        if (name.isBlank() || name.length() > MAX_COMPANY_LENGTH) {
            throw badRequest("PHASE0_CARRIER_REQUIRED", "Carrier required", "Inform the carrier that hires the new trucker");
        }
        if (name.equalsIgnoreCase(career.getCompanyName())) {
            throw badRequest("PHASE0_CARRIER_INVALID", "Carrier invalid", "The carrier must be different from the courier company");
        }
        return name;
    }

    private String json(Map<String, Object> value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (JacksonException exception) { throw new IllegalStateException("CDL event could not be serialized", exception); }
    }

    private ApiProblemException badRequest(String code, String title, String detail) {
        return new ApiProblemException(HttpStatus.BAD_REQUEST, code, title, detail);
    }

    private ApiProblemException conflict(String code, String title, String detail) {
        return new ApiProblemException(HttpStatus.CONFLICT, code, title, detail);
    }
}
