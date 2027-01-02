package com.luislipinski.trucklife.phase2.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.career.persistence.CareerRepository;
import com.luislipinski.trucklife.payroll.application.EmploymentSettlementPolicy;
import com.luislipinski.trucklife.payroll.application.EmploymentSettlementService;
import com.luislipinski.trucklife.payroll.application.SettlementItem;
import com.luislipinski.trucklife.phase2.domain.Phase2AffiliationChoice;
import com.luislipinski.trucklife.phase2.domain.Phase2TransitionStatus;
import com.luislipinski.trucklife.phase2.persistence.CarrierContractEntity;
import com.luislipinski.trucklife.phase2.persistence.CarrierContractRepository;
import com.luislipinski.trucklife.phase2.persistence.Phase2TransitionEntity;
import com.luislipinski.trucklife.phase2.persistence.Phase2TransitionRepository;
import com.luislipinski.trucklife.shared.error.ApiProblemException;
import com.luislipinski.trucklife.shared.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class Phase2TransitionService implements Phase2TransitionOperations {
    private final CareerRepository careerRepository;
    private final Phase2TransitionRepository transitionRepository;
    private final CarrierContractRepository carrierContractRepository;
    private final EmploymentSettlementService settlementService;
    private final Phase2JurisdictionCatalog jurisdictionCatalog;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public Phase2TransitionService(
            CareerRepository careerRepository,
            Phase2TransitionRepository transitionRepository,
            CarrierContractRepository carrierContractRepository,
            EmploymentSettlementService settlementService,
            Phase2JurisdictionCatalog jurisdictionCatalog,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.careerRepository = careerRepository;
        this.transitionRepository = transitionRepository;
        this.carrierContractRepository = carrierContractRepository;
        this.settlementService = settlementService;
        this.jurisdictionCatalog = jurisdictionCatalog;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Details getOrCreate(UUID userId, CareerGame game, UUID careerId) {
        CareerEntity career = lockedCareer(userId, game, careerId);
        Phase2TransitionEntity transition = ensureTransition(career);
        refreshPendingSettlement(career, transition);
        CarrierContractEntity contract = carrierContractRepository.findByTransitionId(transition.getId()).orElse(null);
        return new Details(transition, contract, settlementItems(transition), money(career.getBalance()), false);
    }

    @Override
    @Transactional
    public Details complete(UUID userId, CareerGame game, UUID careerId, CompleteCommand command) {
        if (command.operationId() == null) {
            throw badRequest("PHASE2_OPERATION_REQUIRED", "Operation required", "operationId is required");
        }

        Phase2TransitionEntity replay = transitionRepository.findByCompletionOperationId(command.operationId()).orElse(null);
        if (replay != null) {
            if (!replay.getCareerId().equals(careerId)) {
                throw conflict("PHASE2_OPERATION_ID_CONFLICT", "Operation identifier conflict", "The supplied operationId belongs to another career");
            }
            CareerEntity replayCareer = ownedCareer(userId, game, careerId);
            CarrierContractEntity contract = carrierContractRepository.findByTransitionId(replay.getId()).orElse(null);
            return new Details(replay, contract, settlementItems(replay), money(replayCareer.getBalance()), true);
        }

        CareerEntity career = lockedCareer(userId, game, careerId);
        Phase2TransitionEntity transition = ensureTransition(career);
        refreshPendingSettlement(career, transition);
        if (transition.getStatus() == Phase2TransitionStatus.COMPLETED) {
            throw conflict("PHASE2_TRANSITION_COMPLETED", "Phase 2 transition already completed", "This career already completed the Phase 2 onboarding");
        }

        BigDecimal expectedBalance = requiredMoney(command.expectedBalance(), "Expected balance");
        BigDecimal currentBalance = money(career.getBalance());
        if (currentBalance.compareTo(expectedBalance) != 0) {
            throw conflict("PHASE2_BALANCE_CONFLICT", "Career balance changed", "The expected balance no longer matches the current career balance");
        }
        if (command.affiliation() == null) {
            throw badRequest("PHASE2_AFFILIATION_REQUIRED", "Carrier choice required", "Choose whether to remain with the current company or join another carrier");
        }
        if (command.effectiveDay() == null) {
            throw badRequest("PHASE2_EFFECTIVE_DAY_REQUIRED", "Effective day required", "Select the operational weekday for the transition");
        }

        String carrierName;
        String countryCandidate;
        String stateCandidate;
        if (command.affiliation() == Phase2AffiliationChoice.CURRENT_COMPANY) {
            carrierName = transition.getPreviousCompanyName();
            countryCandidate = career.getCountryCode();
            stateCandidate = career.getStateCode();
        } else {
            carrierName = requiredText(command.carrierName(), 160, "Carrier name");
            countryCandidate = command.carrierCountryCode();
            stateCandidate = command.carrierStateCode();
        }

        Phase2JurisdictionCatalog.Jurisdiction jurisdiction;
        try {
            jurisdiction = jurisdictionCatalog.normalizeAndValidate(
                    game,
                    countryCandidate,
                    stateCandidate,
                    career.getCountryCode(),
                    career.getStateCode()
            );
        } catch (IllegalArgumentException ex) {
            throw badRequest("PHASE2_CARRIER_JURISDICTION_INVALID", "Carrier jurisdiction invalid", ex.getMessage());
        }

        Instant now = clock.instant();
        CarrierContractEntity contract = new CarrierContractEntity(
                UUID.randomUUID(),
                careerId,
                transition.getId(),
                carrierName,
                command.affiliation(),
                jurisdiction.countryCode(),
                jurisdiction.stateCode(),
                jurisdiction.compensationRuleKey(),
                career.getCurrentOperationalWeek(),
                command.effectiveDay(),
                now,
                now
        );
        carrierContractRepository.saveAndFlush(contract);

        BigDecimal settlement = transition.getStatutorySettlementAmount().setScale(2, RoundingMode.UNNECESSARY);
        if (settlement.signum() > 0) {
            Map<String,Object> metadata = new LinkedHashMap<>();
            metadata.put("phase2TransitionId", transition.getId().toString());
            metadata.put("previousCompanyName", transition.getPreviousCompanyName());
            metadata.put("terminationReason", transition.getTerminationReason());
            metadata.put("policyVersion", transition.getPolicyVersion());
            metadata.put("terminationCountryCode", transition.getTerminationCountryCode());
            metadata.put("terminationStateCode", transition.getTerminationStateCode());
            settlementService.credit(career, transition.getId(), transition.getPreviousCompanyName(), settlement, metadata, now);
        }

        settlementService.collectCdlSponsorship(career, transition.getPreviousCompanyName(), now);
        career.changeEmployer(carrierName, now);
        transition.complete(command.operationId(), command.effectiveDay(), command.affiliation(), now);
        transitionRepository.saveAndFlush(transition);
        careerRepository.flush();

        return new Details(transition, contract, settlementItems(transition), money(career.getBalance()), false);
    }

    private void refreshPendingSettlement(CareerEntity career, Phase2TransitionEntity transition) {
        if (transition.getStatus() == Phase2TransitionStatus.COMPLETED) return;
        EmploymentSettlementPolicy.Settlement settlement = settlementService.quote(career);
        String snapshotJson = json(settlement.snapshot());
        if (transition.getStatutorySettlementAmount().compareTo(settlement.amount()) == 0
                && Objects.equals(transition.getPolicyVersion(), settlement.policyVersion())
                && Objects.equals(transition.getPolicySource(), settlement.policySource())
                && Objects.equals(transition.getPolicySummary(), settlement.policySummary())
                && Objects.equals(transition.getPolicySnapshotJson(), snapshotJson)) {
            return;
        }
        transition.refreshSettlement(
                settlement.amount(),
                settlement.policyVersion(),
                settlement.policySource(),
                settlement.policySummary(),
                snapshotJson,
                clock.instant()
        );
        transitionRepository.saveAndFlush(transition);
    }

    private Phase2TransitionEntity ensureTransition(CareerEntity career) {
        if (career.getCurrentPhase() < 2) {
            throw conflict(
                    "PHASE2_NOT_UNLOCKED",
                    "Phase 2 is not unlocked",
                    "Acquire the first owned truck before starting the Phase 2 transition"
            );
        }

        Phase2TransitionEntity existing = transitionRepository.findByCareerId(career.getId()).orElse(null);
        if (existing != null) {
            return existing;
        }

        int employmentStartWeek = settlementService.employmentStartWeek(career.getId());
        EmploymentSettlementPolicy.Settlement settlement = settlementService.quote(career);

        Instant now = clock.instant();
        String previousCompany = optionalCompany(career.getCompanyName());
        Phase2TransitionEntity transition = new Phase2TransitionEntity(
                UUID.randomUUID(),
                career.getId(),
                previousCompany,
                career.getGame() == CareerGame.ETS2 ? normalize(career.getCountryCode()) : "US",
                career.getGame() == CareerGame.ATS ? normalize(career.getStateCode()) : null,
                employmentStartWeek,
                career.getCurrentOperationalWeek(),
                settlement.amount(),
                career.getDisplayCurrency(),
                settlement.policyVersion(),
                settlement.policySource(),
                settlement.policySummary(),
                json(settlement.snapshot()),
                now,
                now
        );
        return transitionRepository.saveAndFlush(transition);
    }

    private String optionalCompany(String value) {
        String company = value == null ? "" : value.strip();
        return company.isBlank() ? "Transportadora da Fase 1" : company;
    }

    private String requiredText(String value, int maxLength, String label) {
        String result = value == null ? "" : value.strip();
        if (result.isBlank() || result.length() > maxLength) {
            throw badRequest("PHASE2_FIELD_INVALID", "Phase 2 data invalid", label + " is required and must not exceed " + maxLength + " characters");
        }
        return result;
    }

    private BigDecimal requiredMoney(BigDecimal value, String label) {
        if (value == null) {
            throw badRequest("PHASE2_VALUE_REQUIRED", "Value required", label + " is required");
        }
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw badRequest("PHASE2_VALUE_INVALID", "Value invalid", label + " supports at most two decimal places");
        }
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private String normalize(String value) {
        return value == null ? null : value.strip().toUpperCase(java.util.Locale.ROOT);
    }

    private String json(Map<String,Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Phase 2 policy snapshot could not be serialized", ex);
        }
    }

    /** Transitions quoted before the items existed have none. */
    private List<SettlementItem> settlementItems(Phase2TransitionEntity transition) {
        try {
            SettlementSnapshot snapshot = objectMapper.readValue(
                    transition.getPolicySnapshotJson().getBytes(StandardCharsets.UTF_8), SettlementSnapshot.class);
            return snapshot.items() == null ? List.of() : List.copyOf(snapshot.items());
        } catch (JacksonException ex) {
            throw new IllegalStateException("Phase 2 policy snapshot could not be read", ex);
        }
    }

    record SettlementSnapshot(List<SettlementItem> items) {}

    private CareerEntity lockedCareer(UUID userId, CareerGame game, UUID careerId) {
        return careerRepository.findForUpdateByIdAndUserIdAndGame(careerId, userId, game)
                .orElseThrow(() -> new ResourceNotFoundException("CAREER_NOT_FOUND", "The requested career does not exist"));
    }

    private CareerEntity ownedCareer(UUID userId, CareerGame game, UUID careerId) {
        return careerRepository.findByIdAndUserIdAndGame(careerId, userId, game)
                .orElseThrow(() -> new ResourceNotFoundException("CAREER_NOT_FOUND", "The requested career does not exist"));
    }

    private ApiProblemException badRequest(String code, String title, String detail) {
        return new ApiProblemException(HttpStatus.BAD_REQUEST, code, title, detail);
    }

    private ApiProblemException conflict(String code, String title, String detail) {
        return new ApiProblemException(HttpStatus.CONFLICT, code, title, detail);
    }
}
