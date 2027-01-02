package com.luislipinski.trucklife.career.persistence;

import com.luislipinski.trucklife.career.domain.CareerGame;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "careers")
public class CareerEntity {
    @Id private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Enumerated(EnumType.STRING) @Column(name = "game_id", nullable = false, length = 10) private CareerGame game;
    @Column(name = "driver_name", nullable = false, length = 120) private String driverName;
    @Column(name = "company_name", length = 160) private String companyName;
    @Column(columnDefinition = "text") private String biography;
    @Column(name = "current_level", nullable = false) private short currentLevel;
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal balance;
    @Column(name = "base_currency", nullable = false, length = 3) private String baseCurrency;
    @Column(name = "display_currency", nullable = false, length = 3) private String displayCurrency;
    @Column(name = "exchange_rate", nullable = false, precision = 18, scale = 8) private BigDecimal exchangeRate;
    @Column(name = "exchange_rate_as_of") private LocalDate exchangeRateAsOf;
    @Column(name = "state_code", length = 10) private String stateCode;
    @Column(name = "country_code", length = 10) private String countryCode;
    @Column(name = "base_city", nullable = false, length = 160) private String baseCity;
    @Column(name = "default_truck_make", length = 80) private String defaultTruckMake;
    @Column(name = "default_truck_model", length = 120) private String defaultTruckModel;
    @Column(name = "city_market_version", length = 40) private String cityMarketVersion;
    @Column(name = "city_market_label", length = 100) private String cityMarketLabel;
    @Column(name = "city_cost_factor", precision = 8, scale = 4) private BigDecimal cityCostFactor;
    @Column(name = "city_salary_factor", precision = 8, scale = 4) private BigDecimal citySalaryFactor;
    @Column(name = "current_phase", nullable = false) private short currentPhase = 1;
    @Column(name = "starting_phase", nullable = false) private short startingPhase = 1;
    @Column(name = "cdl_sponsorship_debt", precision = 14, scale = 2) private BigDecimal cdlSponsorshipDebt;
    @Column(name = "self_employed", nullable = false) private boolean selfEmployed;
    @Column(name = "current_operational_week", nullable = false) private int currentOperationalWeek;
    @Column(name = "current_payroll_month") private Integer currentPayrollMonth;
    @Column(name = "dangerous_goods_qualified", nullable = false) private boolean dangerousGoodsQualified;
    @Column(name = "payroll_level1_gross_override", precision = 14, scale = 2) private BigDecimal payrollLevel1GrossOverride;
    @Column(name = "payroll_route_overrun_rate_override", precision = 14, scale = 2) private BigDecimal payrollRouteOverrunRateOverride;
    @Column(name = "payroll_benefits_override", precision = 14, scale = 2) private BigDecimal payrollBenefitsOverride;
    @Column(name = "payroll_per_diem_rate_override", precision = 14, scale = 2) private BigDecimal payrollPerDiemRateOverride;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Version @Column(nullable = false) private long version;

    protected CareerEntity() {}

    public CareerEntity(UUID id, UUID userId, CareerGame game, String driverName, String companyName, String biography,
                        short currentLevel, BigDecimal balance, String baseCurrency, String displayCurrency,
                        BigDecimal exchangeRate, LocalDate exchangeRateAsOf, String stateCode, String countryCode,
                        String baseCity, String defaultTruckMake, String defaultTruckModel, String cityMarketVersion,
                        String cityMarketLabel, BigDecimal cityCostFactor, BigDecimal citySalaryFactor,
                        int currentOperationalWeek, Integer currentPayrollMonth, Instant createdAt, Instant updatedAt) {
        this.id=id; this.userId=userId; this.game=game; this.driverName=driverName; this.companyName=companyName;
        this.biography=biography; this.currentLevel=currentLevel; this.balance=balance; this.baseCurrency=baseCurrency;
        this.displayCurrency=displayCurrency; this.exchangeRate=exchangeRate; this.exchangeRateAsOf=exchangeRateAsOf;
        this.stateCode=stateCode; this.countryCode=countryCode; this.baseCity=baseCity; this.defaultTruckMake=defaultTruckMake;
        this.defaultTruckModel=defaultTruckModel; this.cityMarketVersion=cityMarketVersion; this.cityMarketLabel=cityMarketLabel;
        this.cityCostFactor=cityCostFactor; this.citySalaryFactor=citySalaryFactor; this.currentOperationalWeek=currentOperationalWeek;
        this.currentPayrollMonth=currentPayrollMonth; this.createdAt=createdAt; this.updatedAt=updatedAt;
    }

    public UUID getId(){return id;} public UUID getUserId(){return userId;} public CareerGame getGame(){return game;}
    public String getDriverName(){return driverName;} public String getCompanyName(){return companyName;}
    public String getBiography(){return biography;} public short getCurrentLevel(){return currentLevel;}
    public BigDecimal getBalance(){return balance;} public String getBaseCurrency(){return baseCurrency;}
    public String getDisplayCurrency(){return displayCurrency;} public BigDecimal getExchangeRate(){return exchangeRate;}
    public LocalDate getExchangeRateAsOf(){return exchangeRateAsOf;} public String getStateCode(){return stateCode;}
    public String getCountryCode(){return countryCode;} public String getBaseCity(){return baseCity;}
    public String getDefaultTruckMake(){return defaultTruckMake;} public String getDefaultTruckModel(){return defaultTruckModel;}
    public String getCityMarketVersion(){return cityMarketVersion;} public String getCityMarketLabel(){return cityMarketLabel;}
    public BigDecimal getCityCostFactor(){return cityCostFactor;} public BigDecimal getCitySalaryFactor(){return citySalaryFactor;}
    public short getCurrentPhase(){return currentPhase;} public int getCurrentOperationalWeek(){return currentOperationalWeek;} public Integer getCurrentPayrollMonth(){return currentPayrollMonth;}
    public short getStartingPhase(){return startingPhase;}
    /** What the driver owes the carrier that paid the CDL school, until reaching Level 2. */
    public BigDecimal getCdlSponsorshipDebt(){return cdlSponsorshipDebt;}
    /** A courier without a company, who lives from deliveries with an owned car. */
    public boolean isSelfEmployed(){return selfEmployed;}
    public boolean isDangerousGoodsQualified(){return dangerousGoodsQualified;}
    public BigDecimal getPayrollLevel1GrossOverride(){return payrollLevel1GrossOverride;}
    public BigDecimal getPayrollRouteOverrunRateOverride(){return payrollRouteOverrunRateOverride;}
    public BigDecimal getPayrollBenefitsOverride(){return payrollBenefitsOverride;}
    public BigDecimal getPayrollPerDiemRateOverride(){return payrollPerDiemRateOverride;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;} public long getVersion(){return version;}

    public void updateProfile(String driverName, String biography, Instant updatedAt) {
        this.driverName=driverName; this.biography=biography; this.updatedAt=updatedAt;
    }

    public void updateDefaultTruck(String defaultTruckMake, String defaultTruckModel, Instant updatedAt) {
        this.defaultTruckMake=defaultTruckMake;
        this.defaultTruckModel=defaultTruckModel;
        this.updatedAt=updatedAt;
    }

    public void changeEmployer(String companyName, Instant updatedAt) {
        this.companyName=companyName; this.updatedAt=updatedAt;
    }

    public void changeBase(String stateCode, String countryCode, String baseCity, String baseCurrency,
                           BigDecimal exchangeRate, LocalDate exchangeRateAsOf, String cityMarketVersion,
                           String cityMarketLabel, BigDecimal cityCostFactor, BigDecimal citySalaryFactor, Instant updatedAt) {
        this.stateCode=stateCode; this.countryCode=countryCode; this.baseCity=baseCity; this.baseCurrency=baseCurrency;
        this.exchangeRate=exchangeRate; this.exchangeRateAsOf=exchangeRateAsOf; this.cityMarketVersion=cityMarketVersion;
        this.cityMarketLabel=cityMarketLabel; this.cityCostFactor=cityCostFactor; this.citySalaryFactor=citySalaryFactor;
        this.updatedAt=updatedAt;
    }

    public void updatePayrollSettings(BigDecimal level1Gross, BigDecimal routeOverrunRate, BigDecimal benefits,
                                      BigDecimal perDiemRate, Instant updatedAt) {
        this.payrollLevel1GrossOverride=level1Gross;
        this.payrollRouteOverrunRateOverride=routeOverrunRate;
        this.payrollBenefitsOverride=benefits;
        this.payrollPerDiemRateOverride=perDiemRate;
        this.updatedAt=updatedAt;
    }

    public void creditBalance(BigDecimal amount, Instant updatedAt) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("Payslip credit must be non-negative");
        }
        this.balance=this.balance.add(amount); this.updatedAt=updatedAt;
    }

    public void debitBalance(BigDecimal amount, Instant updatedAt) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("Balance debit must be non-negative");
        }
        this.balance=this.balance.subtract(amount); this.updatedAt=updatedAt;
    }

    public void startAsCourier() {
        if (game != CareerGame.ATS) throw new IllegalStateException("Only ATS careers can start as a courier");
        this.currentPhase = 0;
        this.startingPhase = 0;
    }

    public void leaveCourierCompany(Instant updatedAt) {
        if (this.currentPhase != 0 || this.selfEmployed) throw new IllegalStateException("There is no courier company to leave");
        this.selfEmployed = true;
        this.companyName = null;
        this.updatedAt = updatedAt;
    }

    public void joinCourierCompany(String companyName, Instant updatedAt) {
        if (this.currentPhase != 0 || !this.selfEmployed) throw new IllegalStateException("The courier already has a company");
        this.selfEmployed = false;
        this.companyName = companyName;
        this.updatedAt = updatedAt;
    }

    /** Ends Phase 0: the driver joins a carrier as a Level 1 trucker and leaves the courier car behind. */
    public void obtainCdl(String carrierName, BigDecimal sponsorshipDebt, Instant updatedAt) {
        if (this.currentPhase != 0) throw new IllegalStateException("The career is not in Phase 0");
        this.currentPhase = 1;
        this.selfEmployed = false;
        this.companyName = carrierName;
        this.cdlSponsorshipDebt = sponsorshipDebt;
        this.defaultTruckMake = null;
        this.defaultTruckModel = null;
        this.payrollLevel1GrossOverride = null;
        this.payrollRouteOverrunRateOverride = null;
        this.updatedAt = updatedAt;
    }

    public void clearCdlSponsorship(Instant updatedAt) {
        this.cdlSponsorshipDebt = null;
        this.updatedAt = updatedAt;
    }

    public void unlockPhase2(Instant updatedAt) {
        if (this.currentPhase < 2) {
            this.currentPhase = 2;
            this.updatedAt = updatedAt;
        }
    }

    public void promoteTo(short targetLevel, Instant updatedAt) {
        if (targetLevel != this.currentLevel + 1 || targetLevel < 2 || targetLevel > 3) {
            throw new IllegalArgumentException("Career promotion must advance exactly one level");
        }
        this.currentLevel = targetLevel;
        this.cdlSponsorshipDebt = null;
        this.updatedAt = updatedAt;
    }

    public void qualifyDangerousGoods(Instant updatedAt) {
        this.dangerousGoodsQualified = true;
        this.updatedAt = updatedAt;
    }

    public void advanceOperationalWeek(Instant updatedAt) {
        this.currentOperationalWeek += 1; this.updatedAt=updatedAt;
    }

    public void advancePayrollMonth(Instant updatedAt) {
        if (this.currentPayrollMonth == null || this.currentPayrollMonth < 1) {
            throw new IllegalStateException("Only ETS2 careers have an operational payroll month");
        }
        this.currentPayrollMonth += 1; this.updatedAt=updatedAt;
    }
}
