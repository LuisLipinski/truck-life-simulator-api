package com.luislipinski.trucklife.payroll.application;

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
import com.luislipinski.trucklife.payroll.persistence.PayslipEntity;
import com.luislipinski.trucklife.payroll.persistence.PayslipRepository;
import com.luislipinski.trucklife.shared.error.ApiProblemException;
import com.luislipinski.trucklife.shared.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Quotes and pays what the driver is owed when leaving a company, for another one or for an owned truck. */
@Service
public class EmploymentSettlementService implements EmployerExitSettlement {
    private static final int LEDGER_ENTRY_ORDER = 18;
    private static final int REPAYMENT_ENTRY_ORDER = 19;
    private static final TypeReference<Map<String, Object>> SNAPSHOT_TYPE = new TypeReference<>() {};

    private final CareerRepository careerRepository;
    private final CareerEventRepository eventRepository;
    private final PayslipRepository payslipRepository;
    private final EmploymentSettlementPolicy policy;
    private final LedgerWriter ledgerWriter;
    private final ObjectMapper objectMapper;

    public EmploymentSettlementService(
            CareerRepository careerRepository,
            CareerEventRepository eventRepository,
            PayslipRepository payslipRepository,
            EmploymentSettlementPolicy policy,
            LedgerWriter ledgerWriter,
            ObjectMapper objectMapper
    ) {
        this.careerRepository = careerRepository;
        this.eventRepository = eventRepository;
        this.payslipRepository = payslipRepository;
        this.policy = policy;
        this.ledgerWriter = ledgerWriter;
        this.objectMapper = objectMapper;
    }

    /** What the driver would receive by leaving the current company now. */
    @Transactional(readOnly = true)
    public Quote quoteForOwner(UUID userId, CareerGame game, UUID careerId) {
        CareerEntity career = careerRepository.findByIdAndUserIdAndGame(careerId, userId, game)
                .orElseThrow(() -> new ResourceNotFoundException("CAREER_NOT_FOUND", "The requested career does not exist"));
        if (career.getCurrentPhase() >= 2) {
            throw new ApiProblemException(HttpStatus.CONFLICT, "PHASE1_EMPLOYMENT_ENDED", "Employment ended",
                    "The career already left its last employer");
        }
        return new Quote(career.getCompanyName(), career.getDisplayCurrency(), quote(career));
    }

    public EmploymentSettlementPolicy.Settlement quote(CareerEntity career) {
        Instant lastChange = lastEmployerChange(career.getId()).map(CareerEventEntity::getRecordedAt).orElse(null);
        // A payslip belongs to the company that paid it, even when its weeks were closed before the change.
        List<PayslipEntity> payslips = payslipRepository.findAllByCareerIdOrderByGeneratedAtDescIdDesc(career.getId()).stream()
                .filter(payslip -> lastChange == null || payslip.getGeneratedAt().isAfter(lastChange))
                .filter(payslip -> !settledBeforeImport(career, payslip))
                .toList();
        return policy.quote(career, payslips);
    }

    public int employmentStartWeek(UUID careerId) {
        return lastEmployerChange(careerId).map(CareerEventEntity::getOperationalWeek).orElse(1);
    }

    @Override
    public Map<String, Object> payOnEmployerChange(CareerEntity career, UUID eventId, Instant now) {
        EmploymentSettlementPolicy.Settlement settlement = quote(career);
        String companyName = career.getCompanyName();
        if (settlement.amount().signum() > 0) {
            credit(career, eventId, companyName, settlement.amount(), settlement.snapshot(), now);
        }
        BigDecimal repayment = collectCdlSponsorship(career, companyName, now);
        if (settlement.amount().signum() <= 0 && repayment.signum() <= 0) return Map.of();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("amount", settlement.amount());
        details.put("currency", career.getDisplayCurrency());
        details.put("policyVersion", settlement.policyVersion());
        details.put("items", settlement.items());
        if (repayment.signum() > 0) details.put("cdlRepayment", repayment);
        return details;
    }

    /** A driver who leaves the carrier that paid the CDL school before Level 2 pays the course back. */
    public BigDecimal collectCdlSponsorship(CareerEntity career, String companyName, Instant now) {
        BigDecimal debt = career.getCdlSponsorshipDebt();
        if (debt == null || debt.signum() <= 0) return BigDecimal.ZERO.setScale(2);
        BigDecimal amount = debt.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal balance = career.getBalance().setScale(2, RoundingMode.UNNECESSARY);
        ledgerWriter.ensureOpeningBalance(career.getId(), balance, career.getDisplayCurrency(), null, career.getCreatedAt());
        ledgerWriter.record(new LedgerEntryDraft(
                career.getId(),
                LedgerEntryType.BALANCE_ADJUSTMENT,
                LedgerSourceType.BALANCE_ADJUSTMENT,
                UUID.randomUUID(),
                REPAYMENT_ENTRY_ORDER,
                career.getCurrentOperationalWeek(),
                null,
                amount.negate(),
                amount.negate(),
                BigDecimal.ZERO.setScale(2),
                balance,
                balance.subtract(amount),
                null,
                null,
                career.getDisplayCurrency(),
                "Devolução do curso de CDL" + (companyName == null || companyName.isBlank() ? "" : " à " + companyName.strip()),
                Map.of("policyVersion", CourierPolicy.VERSION),
                now
        ));
        career.debitBalance(amount, now);
        career.clearCdlSponsorship(now);
        return amount;
    }

    public void credit(CareerEntity career, UUID sourceId, String companyName, BigDecimal amount,
                       Map<String, Object> metadata, Instant now) {
        BigDecimal balance = career.getBalance().setScale(2, RoundingMode.UNNECESSARY);
        boolean monthly = career.getGame() == CareerGame.ETS2;
        ledgerWriter.ensureOpeningBalance(career.getId(), balance, career.getDisplayCurrency(), monthly ? 1 : null,
                career.getCreatedAt());
        ledgerWriter.record(new LedgerEntryDraft(
                career.getId(),
                LedgerEntryType.BALANCE_ADJUSTMENT,
                LedgerSourceType.BALANCE_ADJUSTMENT,
                sourceId,
                LEDGER_ENTRY_ORDER,
                career.getCurrentOperationalWeek(),
                monthly ? career.getCurrentPayrollMonth() : null,
                amount,
                amount,
                BigDecimal.ZERO.setScale(2),
                balance,
                balance.add(amount),
                null,
                null,
                career.getDisplayCurrency(),
                "Rescisão" + (companyName == null || companyName.isBlank() ? "" : " da " + companyName.strip()),
                metadata,
                now
        ));
        career.creditBalance(amount, now);
    }

    private Optional<CareerEventEntity> lastEmployerChange(UUID careerId) {
        return eventRepository.findAllByCareerIdOrderByOperationalWeekAscRecordedAtAscIdAsc(careerId).stream()
                .filter(event -> event.getType() == CareerEventType.EMPLOYER_CHANGED)
                .reduce((first, second) -> second);
    }

    /** An imported career brings no events, so its own payslips tell which ones a previous company already settled. */
    private boolean settledBeforeImport(CareerEntity career, PayslipEntity payslip) {
        try {
            Object original = objectMapper.readValue(
                    payslip.getContextSnapshotJson().getBytes(StandardCharsets.UTF_8), SNAPSHOT_TYPE).get("legacySnapshot");
            if (!(original instanceof Map<?, ?> period)) return false;
            if (Boolean.TRUE.equals(period.get("exitSettled"))) return true;
            Object employer = period.get("employer");
            return employer != null && !String.valueOf(employer).isBlank()
                    && !String.valueOf(employer).strip().equals(career.getCompanyName());
        } catch (JacksonException exception) {
            throw new IllegalStateException("Payslip snapshot could not be read", exception);
        }
    }

    public record Quote(String companyName, String currency, EmploymentSettlementPolicy.Settlement settlement) {}
}
