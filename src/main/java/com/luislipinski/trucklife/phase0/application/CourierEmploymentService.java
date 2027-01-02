package com.luislipinski.trucklife.phase0.application;

import com.luislipinski.trucklife.career.application.EmployerExitSettlement;
import com.luislipinski.trucklife.career.domain.CareerEventType;
import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.domain.CourierPolicy;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.career.persistence.CareerEventEntity;
import com.luislipinski.trucklife.career.persistence.CareerEventRepository;
import com.luislipinski.trucklife.career.persistence.CareerRepository;
import com.luislipinski.trucklife.shared.error.ApiProblemException;
import com.luislipinski.trucklife.shared.error.ResourceNotFoundException;
import com.luislipinski.trucklife.trip.application.OwnCarLookup;
import com.luislipinski.trucklife.trip.persistence.TripRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class CourierEmploymentService implements CourierEmploymentOperations {
    private static final int MAX_COMPANY_LENGTH = 160;

    private final CareerRepository careerRepository;
    private final CareerEventRepository eventRepository;
    private final TripRepository tripRepository;
    private final OwnCarLookup ownCarLookup;
    private final EmployerExitSettlement exitSettlement;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public CourierEmploymentService(CareerRepository careerRepository, CareerEventRepository eventRepository,
                                    TripRepository tripRepository, OwnCarLookup ownCarLookup,
                                    EmployerExitSettlement exitSettlement, ObjectMapper objectMapper, Clock clock) {
        this.careerRepository = careerRepository;
        this.eventRepository = eventRepository;
        this.tripRepository = tripRepository;
        this.ownCarLookup = ownCarLookup;
        this.exitSettlement = exitSettlement;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Employment resign(UUID userId, CareerGame game, UUID careerId, ResignCommand command) {
        CareerEntity career = courierBetweenWeeks(userId, game, careerId, command.expectedOperationalWeek());
        if (career.isSelfEmployed()) {
            throw conflict("PHASE0_SELF_EMPLOYED", "Already self-employed", "This courier has no company to leave");
        }
        if (!ownCarLookup.hasOwnCar(careerId)) {
            throw conflict("PHASE0_CAR_REQUIRED", "Own car required", "Without a company, a courier needs an owned car to work");
        }
        Instant now = clock.instant();
        UUID eventId = UUID.randomUUID();
        String previousCompany = career.getCompanyName();
        Map<String, Object> settlement = exitSettlement.payOnEmployerChange(career, eventId, now);
        career.leaveCourierCompany(now);
        recordEvent(career, eventId, command.effectiveDay(), previousCompany, null, "SELF_EMPLOYED", settlement, now);
        return employment(career, settlement);
    }

    @Override
    @Transactional
    public Employment hire(UUID userId, CareerGame game, UUID careerId, HireCommand command) {
        CareerEntity career = courierBetweenWeeks(userId, game, careerId, command.expectedOperationalWeek());
        if (!career.isSelfEmployed()) {
            throw conflict("PHASE0_ALREADY_EMPLOYED", "Already employed", "This courier already works for a company");
        }
        String companyName = command.companyName() == null ? "" : command.companyName().strip();
        if (companyName.isBlank() || companyName.length() > MAX_COMPANY_LENGTH) {
            throw new ApiProblemException(HttpStatus.BAD_REQUEST, "PHASE0_COMPANY_REQUIRED", "Company required",
                    "Inform the company that hires the courier");
        }
        Instant now = clock.instant();
        career.joinCourierCompany(companyName, now);
        recordEvent(career, UUID.randomUUID(), command.effectiveDay(), null, companyName, "HIRED", Map.of(), now);
        return employment(career, Map.of());
    }

    /** The salary covers a whole week, so the courier only changes sides between two of them. */
    private CareerEntity courierBetweenWeeks(UUID userId, CareerGame game, UUID careerId, int expectedWeek) {
        CareerEntity career = careerRepository.findForUpdateByIdAndUserIdAndGame(careerId, userId, game)
                .orElseThrow(() -> new ResourceNotFoundException("CAREER_NOT_FOUND", "The requested career does not exist"));
        if (!CourierPolicy.isCourier(career.getCurrentPhase())) {
            throw conflict("PHASE0_COMPLETED", "Phase 0 completed", "This driver is no longer a courier");
        }
        if (expectedWeek != career.getCurrentOperationalWeek()) {
            throw conflict("PHASE0_CAREER_CHANGED", "Career changed", "The expected week no longer matches the career");
        }
        if (tripRepository.existsByCareerIdAndOperationalWeek(careerId, expectedWeek)) {
            throw conflict("PHASE0_WEEK_OPEN", "Week still open", "Close the current week before changing how the courier works");
        }
        return career;
    }

    private void recordEvent(CareerEntity career, UUID eventId, DayOfWeek effectiveDay, String previousCompany, String nextCompany,
                        String courierEmployment, Map<String, Object> settlement, Instant now) {
        Map<String, Object> company = new LinkedHashMap<>();
        company.put("previous", previousCompany == null ? "" : previousCompany);
        company.put("next", nextCompany == null ? "" : nextCompany);
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("company", company);
        changes.put("courierEmployment", courierEmployment);
        if (!settlement.isEmpty()) changes.put("settlement", settlement);
        careerRepository.flush();
        eventRepository.saveAndFlush(new CareerEventEntity(eventId, career.getId(), CareerEventType.EMPLOYER_CHANGED,
                career.getCurrentOperationalWeek(), effectiveDay, now, json(changes)));
    }

    private Employment employment(CareerEntity career, Map<String, Object> settlement) {
        Object amount = settlement.get("amount");
        return new Employment(career.getId(), career.isSelfEmployed(), career.getCompanyName(),
                career.getBalance().setScale(2, RoundingMode.UNNECESSARY), career.getDisplayCurrency(),
                amount instanceof BigDecimal value ? value : BigDecimal.ZERO.setScale(2));
    }

    private String json(Map<String, Object> value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (JacksonException exception) { throw new IllegalStateException("Courier employment event could not be serialized", exception); }
    }

    private ApiProblemException conflict(String code, String title, String detail) {
        return new ApiProblemException(HttpStatus.CONFLICT, code, title, detail);
    }
}
