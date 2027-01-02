package com.luislipinski.trucklife.finance.application;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.finance.application.FinancingOperations.Offer;
import com.luislipinski.trucklife.finance.domain.FinancialContractStatus;
import com.luislipinski.trucklife.finance.domain.FinancialPaymentFrequency;
import com.luislipinski.trucklife.finance.persistence.FinancialContractEntity;
import com.luislipinski.trucklife.finance.persistence.FinancialContractRepository;
import com.luislipinski.trucklife.finance.persistence.FinancialInstallmentEntity;
import com.luislipinski.trucklife.finance.persistence.FinancialInstallmentRepository;
import com.luislipinski.trucklife.payroll.application.PayrollReferenceIncome;
import com.luislipinski.trucklife.shared.error.ApiProblemException;
import com.luislipinski.trucklife.shared.rules.CareerRulesProperties;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Keeps personal loans proportional to income: every open installment together may use only a share of the
 * recent gross pay. Without this rule any amount was approved instantly and the career economy lost its meaning.
 */
@Component
public class PersonalLoanLimitPolicy {

    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);
    private static final BigDecimal WEEKS_PER_YEAR = BigDecimal.valueOf(52);
    private static final BigDecimal BIWEEKS_PER_YEAR = BigDecimal.valueOf(26);

    private final FinancialContractRepository contractRepository;
    private final FinancialInstallmentRepository installmentRepository;
    private final PayrollReferenceIncome referenceIncome;
    private final CareerRulesProperties rules;

    public PersonalLoanLimitPolicy(
            FinancialContractRepository contractRepository,
            FinancialInstallmentRepository installmentRepository,
            PayrollReferenceIncome referenceIncome,
            CareerRulesProperties rules
    ) {
        this.contractRepository = contractRepository;
        this.installmentRepository = installmentRepository;
        this.referenceIncome = referenceIncome;
        this.rules = rules;
    }

    /** Offers whose installment fits the career income; fails with the highest possible amount when none fits. */
    public List<Offer> affordable(CareerEntity career, List<Offer> offers) {
        BigDecimal capacity = capacityPerPeriod(career);
        List<Offer> fitting = offers.stream().filter(offer -> fits(career, offer, capacity)).toList();
        if (fitting.isEmpty()) throw exceeded(career, offers, capacity);
        return fitting;
    }

    public void ensureAffordable(CareerEntity career, Offer offer) {
        affordable(career, List.of(offer));
    }

    private BigDecimal capacityPerPeriod(CareerEntity career) {
        List<FinancialContractEntity> open = contractRepository.findAllByCareerIdAndStatusInOrderByCreatedAtAscIdAsc(
                career.getId(),
                List.of(FinancialContractStatus.ACTIVE, FinancialContractStatus.DELINQUENT, FinancialContractStatus.DEFAULTED)
        );
        if (open.stream().anyMatch(contract -> contract.getStatus() == FinancialContractStatus.DEFAULTED)) {
            return BigDecimal.ZERO;
        }
        BigDecimal committed = open.stream()
                .map(contract -> perPeriod(career.getGame(), nextInstallment(contract), contract.getPaymentFrequency()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return referenceIncome.grossPerPeriod(career)
                .multiply(rules.personalLoanIncomeShare())
                .subtract(committed)
                .max(BigDecimal.ZERO);
    }

    private BigDecimal nextInstallment(FinancialContractEntity contract) {
        return installmentRepository.findAllByContractIdAndScheduleVersionOrderByInstallmentNumberAsc(
                        contract.getId(), contract.getCurrentScheduleVersion()).stream()
                .filter(FinancialInstallmentEntity::isOpen)
                .findFirst()
                .map(FinancialInstallmentEntity::getScheduledAmount)
                .orElse(BigDecimal.ZERO);
    }

    private boolean fits(CareerEntity career, Offer offer, BigDecimal capacity) {
        return perPeriod(career.getGame(), offer.installmentAmount(), offer.paymentFrequency()).compareTo(capacity) <= 0;
    }

    private BigDecimal perPeriod(CareerGame game, BigDecimal installment, FinancialPaymentFrequency frequency) {
        BigDecimal paymentsPerYear = switch (frequency) {
            case WEEKLY -> WEEKS_PER_YEAR;
            case BIWEEKLY -> BIWEEKS_PER_YEAR;
            case MONTHLY -> MONTHS_PER_YEAR;
        };
        BigDecimal periodsPerYear = game == CareerGame.ATS ? WEEKS_PER_YEAR : MONTHS_PER_YEAR;
        return installment.multiply(paymentsPerYear).divide(periodsPerYear, MathContext.DECIMAL64);
    }

    private ApiProblemException exceeded(CareerEntity career, List<Offer> offers, BigDecimal capacity) {
        BigDecimal maximum = offers.stream()
                .map(offer -> offer.principal()
                        .multiply(capacity)
                        .divide(perPeriod(career.getGame(), offer.installmentAmount(), offer.paymentFrequency()),
                                0, RoundingMode.DOWN))
                .max(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO)
                .setScale(2);
        return new ApiProblemException(
                HttpStatus.CONFLICT,
                "PERSONAL_LOAN_LIMIT_EXCEEDED",
                "Personal loan limit exceeded",
                "The installments would exceed the share of income available for loans",
                Map.of("maximumAmount", maximum, "currency", career.getDisplayCurrency())
        );
    }
}
