package com.luislipinski.trucklife.phase0.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.luislipinski.trucklife.career.api.CareerResponse;
import com.luislipinski.trucklife.career.persistence.CareerEntity;
import com.luislipinski.trucklife.career.persistence.CareerEventRepository;
import com.luislipinski.trucklife.career.persistence.CareerRepository;
import com.luislipinski.trucklife.identity.application.JwtAccessTokenIssuer;
import com.luislipinski.trucklife.identity.domain.UserRole;
import com.luislipinski.trucklife.identity.domain.UserStatus;
import com.luislipinski.trucklife.identity.persistence.UserEntity;
import com.luislipinski.trucklife.identity.persistence.UserRepository;
import com.luislipinski.trucklife.ledger.persistence.LedgerEntryEntity;
import com.luislipinski.trucklife.ledger.persistence.LedgerEntryRepository;
import com.luislipinski.trucklife.payroll.persistence.PayrollPeriodRepository;
import com.luislipinski.trucklife.phase0.application.CdlOperations;
import com.luislipinski.trucklife.payroll.persistence.PayslipLineRepository;
import com.luislipinski.trucklife.payroll.persistence.PayslipRepository;
import com.luislipinski.trucklife.trip.api.TripResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@ActiveProfiles("test")
@Testcontainers
class Phase0ApiIntegrationTest {
    private static final String CAREERS_PATH = "/api/v1/careers";

    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));

    @Autowired private RestTestClient restTestClient;
    @Autowired private UserRepository userRepository;
    @Autowired private CareerRepository careerRepository;
    @Autowired private CareerEventRepository eventRepository;
    @Autowired private PayslipRepository payslipRepository;
    @Autowired private PayslipLineRepository payslipLineRepository;
    @Autowired private PayrollPeriodRepository payrollPeriodRepository;
    @Autowired private LedgerEntryRepository ledgerRepository;
    @Autowired private JwtAccessTokenIssuer accessTokenIssuer;

    @BeforeEach
    void cleanPersistence() {
        ledgerRepository.deleteAllInBatch();
        payslipLineRepository.deleteAllInBatch();
        payrollPeriodRepository.deleteAllInBatch();
        payslipRepository.deleteAllInBatch();
        eventRepository.deleteAllInBatch();
        careerRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void courierPaysTheSchoolAndStartsPhaseOneWithTheSameMoney() {
        String token = accessToken(saveUser("cdl-own@example.com"));
        CareerResponse career = createCourier(token, "CA", "Los Angeles, CA", "8000.00");
        assertThat(career.currentPhase()).isZero();
        assertThat(career.startingPhase()).isZero();
        TripResponse delivery = deliver(token, career.id(), "monday", 5);
        assertThat(delivery.careerPhase()).isZero();
        assertThat(delivery.courierCargo().name()).isEqualTo("DOCUMENTS");
        assertThat(delivery.customerRating()).isEqualTo((short) 5);

        obtain(token, career.id(), "OWN_MONEY", "Pacific Haul").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_WEEK_OPEN");
        deliver(token, career.id(), "tuesday", 5);
        deliver(token, career.id(), "wednesday", 4);
        restTestClient.post().uri(path(career.id(), "/payslips")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("expectedOperationalWeek", 1))
                .exchange().expectStatus().isCreated().expectBody()
                .jsonPath("$.lines[?(@.code == 'BASE_SALARY')].amount").isEqualTo(898.13)
                .jsonPath("$.lines[?(@.code == 'CUSTOMER_BONUS')].amount").isEqualTo(44.91);

        CdlOperations.Status before = status(token, career.id());
        assertThat(before.schoolPrice()).isEqualByComparingTo("5000.00");
        assertThat(before.deliveries()).isEqualTo(3);
        assertThat(before.averageRating()).isEqualByComparingTo("4.67");
        assertThat(before.weekOpen()).isFalse();
        assertThat(before.sponsorshipAvailable()).isFalse();
        obtain(token, career.id(), "CARRIER", "Pacific Haul").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_SPONSORSHIP_UNAVAILABLE");
        obtain(token, career.id(), "OWN_MONEY", "Road Logistics").expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_CARRIER_INVALID");

        obtain(token, career.id(), "OWN_MONEY", "Pacific Haul").expectStatus().isOk().expectBody()
                .jsonPath("$.currentPhase").isEqualTo(1).jsonPath("$.companyName").isEqualTo("Pacific Haul")
                .jsonPath("$.sponsorshipDebt").doesNotExist();
        CareerEntity trucker = career(career.id());
        assertThat(trucker.getCurrentPhase()).isEqualTo((short) 1);
        assertThat(trucker.getStartingPhase()).isZero();
        assertThat(trucker.getCurrentLevel()).isEqualTo((short) 1);
        assertThat(trucker.getDefaultTruckMake()).isNull();
        List<LedgerEntryEntity> ledger = ledgerRepository
                .findAllByCareerIdOrderByRecordedAtDescEntryOrderDescIdDesc(career.id(), Pageable.ofSize(2));
        assertThat(ledger).extracting(LedgerEntryEntity::getDescription)
                .containsExactly("Rescisão da Road Logistics", "Curso de CDL");
        assertThat(trucker.getBalance()).isEqualByComparingTo(
                before.balance().subtract(before.schoolPrice()).add(ledger.getFirst().getBalanceDelta()));
        restTestClient.get().uri(path(career.id(), "/events")).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$[0].type").isEqualTo("EMPLOYER_CHANGED")
                .jsonPath("$[0].changes.company.next").isEqualTo("Pacific Haul")
                .jsonPath("$[0].changes.cdl.funding").isEqualTo("OWN_MONEY");

        restTestClient.get().uri(path(career.id(), "/progression")).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.totalDistance").isEqualTo(0.0);
        obtain(token, career.id(), "OWN_MONEY", "Other Haul").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_COMPLETED");
    }

    @Test
    void carrierPaysTheSchoolOfAGoodCourierAndChargesItWhenTheDriverLeavesEarly() {
        String token = accessToken(saveUser("cdl-carrier@example.com"));
        CareerResponse career = createCourier(token, "TX", "Dallas, TX", "100.00");
        for (String day : List.of("monday", "tuesday", "wednesday", "thursday", "friday")) deliver(token, career.id(), day, 4);
        generatePayslip(token, career.id(), 1);
        for (String day : List.of("monday", "tuesday", "wednesday", "thursday", "friday")) deliver(token, career.id(), day, 4);
        generatePayslip(token, career.id(), 2);
        obtain(token, career.id(), "OWN_MONEY", "Lone Star Haul").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_BALANCE_INSUFFICIENT");
        assertThat(status(token, career.id()).sponsorshipAvailable()).isTrue();

        BigDecimal before = career(career.id()).getBalance();
        obtain(token, career.id(), "CARRIER", "Lone Star Haul").expectStatus().isOk().expectBody()
                .jsonPath("$.sponsorshipDebt").isEqualTo(5000.0);
        assertThat(career(career.id()).getBalance()).isEqualByComparingTo(before);

        restTestClient.patch().uri(path(career.id(), "/employer")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("version", career(career.id()).getVersion(), "companyName", "Other Haul", "effectiveDay", "monday"))
                .exchange().expectStatus().isOk();
        CareerEntity left = career(career.id());
        assertThat(left.getCdlSponsorshipDebt()).isNull();
        assertThat(left.getBalance()).isEqualByComparingTo(before.subtract(new BigDecimal("5000.00")));
        restTestClient.get().uri(path(career.id(), "/events")).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$[1].changes.settlement.cdlRepayment").isEqualTo(5000.0);
    }

    @Test
    void reachingLevelTwoEndsTheCommitmentWithTheCarrier() {
        String token = accessToken(saveUser("cdl-level2@example.com"));
        CareerEntity driver = career(createCourier(token, "TX", "Dallas, TX", "100.00").id());
        driver.obtainCdl("Lone Star Haul", new BigDecimal("5000.00"), Instant.now());
        driver.promoteTo((short) 2, Instant.now());
        assertThat(driver.getCdlSponsorshipDebt()).isNull();
    }

    @Test
    void keepsTruckerFeaturesClosedAndCourierDataInPhaseZero() {
        String token = accessToken(saveUser("cdl-rules@example.com"));
        CareerResponse courier = createCourier(token, "TX", "Dallas, TX", "90000.00");
        Map<String, Object> withoutRating = deliveryBody("monday", 5);
        withoutRating.remove("customerRating");
        create(token, courier.id(), withoutRating).expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("TRIP_DELIVERY_INVALID");
        Map<String, Object> deadhead = deliveryBody("monday", 5);
        deadhead.put("type", "DEADHEAD");
        create(token, courier.id(), deadhead).expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("TRIP_TYPE_INVALID");

        Map<String, Object> truck = new LinkedHashMap<>();
        truck.put("operationId", UUID.randomUUID()); truck.put("acquisitionType", "CASH"); truck.put("vehicleCondition", "USED");
        truck.put("purchaseCountryCode", "US"); truck.put("purchaseStateCode", "TX");
        truck.put("make", "Kenworth"); truck.put("model", "T680"); truck.put("initialOdometer", 0);
        truck.put("purchasePrice", 50000); truck.put("expectedOperationalWeek", 1); truck.put("expectedBalance", 90000);
        restTestClient.post().uri(path(courier.id(), "/vehicles/acquisitions")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(truck).exchange().expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_TRUCK_UNAVAILABLE");

        CareerResponse trucker = createCareer(token, "ATS", "TX", "Dallas, TX", "5000.00", 1).expectStatus().isCreated()
                .expectBody(CareerResponse.class).returnResult().getResponseBody();
        assertThat(Objects.requireNonNull(trucker).currentPhase()).isEqualTo((short) 1);
        create(token, trucker.id(), deliveryBody("monday", 5)).expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("TRIP_DELIVERY_INVALID");
        createCareer(token, "ETS2", null, "Berlin, Alemanha", "5000.00", 0).expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("CAREER_STARTING_PHASE_INVALID");
    }

    @Test
    void ownCarAllowsSideJobsOutsideTheCompanyHours() {
        String token = accessToken(saveUser("own-car@example.com"));
        CareerResponse career = createCourier(token, "TX", "Dallas, TX", "20000.00");
        create(token, career.id(), ownDelivery("saturday", "08:00:00", "11:00:00")).expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_CAR_REQUIRED");
        resign(token, career.id()).expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("PHASE0_CAR_REQUIRED");

        buy(token, career.id(), "CAR", "9000.00").expectStatus().isCreated().expectBody()
                .jsonPath("$.vehicleKind").isEqualTo("CAR").jsonPath("$.currentPhase").isEqualTo(0)
                .jsonPath("$.phase2Unlocked").isEqualTo(false).jsonPath("$.currentBalance").isEqualTo(11000.0);
        assertThat(career(career.id()).getDefaultTruckModel()).isEqualTo("Bronco");
        buy(token, career.id(), "CAR", "9000.00").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_CAR_ALREADY_ACQUIRED");

        create(token, career.id(), ownDelivery("monday", "05:00:00", "07:30:00")).expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_WORK_HOURS");
        Map<String, Object> untilMonday = ownDelivery("sunday", "20:00:00", "08:00:00");
        untilMonday.put("arrivalDay", "monday");
        create(token, career.id(), untilMonday).expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_WORK_HOURS");
        create(token, career.id(), ownDelivery("monday", "15:30:00", "18:30:00")).expectStatus().isCreated().expectBody()
                .jsonPath("$.ownAccount").isEqualTo(true);
        assertThat(deliver(token, career.id(), "monday", 5).ownAccount()).isFalse();

        restTestClient.get().uri(path(career.id(), "/payslips/preview")).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.grossAmount").isEqualTo(776.16).jsonPath("$.ownAccountIncome").isEqualTo(168.0)
                .jsonPath("$.lines[?(@.code == 'OWN_INCOME_TAX')].amount").isEqualTo(8.5);
        restTestClient.post().uri(path(career.id(), "/payslips")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("expectedOperationalWeek", 1))
                .exchange().expectStatus().isCreated().expectBody()
                .jsonPath("$.grossAmount").isEqualTo(776.16).jsonPath("$.overrunMinutes").isEqualTo(0)
                .jsonPath("$.ownAccountIncome").isEqualTo(168.0).jsonPath("$.ownAccountCost").isEqualTo(91.8)
                .jsonPath("$.ownAccountTax").isEqualTo(19.27).jsonPath("$.totalDistance").isEqualTo(316.0)
                .jsonPath("$.lines[?(@.code == 'OWN_DELIVERIES')].amount").isEqualTo(168.0);
        var payslip = payslipRepository.findAllByCareerIdOrderByGeneratedAtDescIdDesc(career.id()).getFirst();
        assertThat(payslip.getDepositAmount()).isEqualByComparingTo(payslip.getNetSalaryAmount().add(new BigDecimal("56.93")));
        assertThat(career(career.id()).getBalance()).isEqualByComparingTo(new BigDecimal("11000.00").add(payslip.getDepositAmount()));
    }

    @Test
    void courierLeavesTheCompanyWorksAloneAndCanBeHiredAgain() {
        String token = accessToken(saveUser("resignation@example.com"));
        CareerResponse career = createCourier(token, "CA", "Los Angeles, CA", "20000.00");
        buy(token, career.id(), "CAR", "9000.00").expectStatus().isCreated();
        deliver(token, career.id(), "monday", 5);
        resign(token, career.id()).expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("PHASE0_WEEK_OPEN");
        generatePayslip(token, career.id(), 1);
        BigDecimal before = career(career.id()).getBalance();

        resign(token, career.id()).expectStatus().isOk().expectBody()
                .jsonPath("$.selfEmployed").isEqualTo(true).jsonPath("$.companyName").doesNotExist();
        CareerEntity alone = career(career.id());
        assertThat(alone.isSelfEmployed()).isTrue();
        assertThat(alone.getBalance()).isGreaterThan(before);
        resign(token, career.id()).expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("PHASE0_SELF_EMPLOYED");
        create(token, career.id(), deliveryBody("monday", 5)).expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_NO_EMPLOYER");
        restTestClient.patch().uri(path(career.id(), "/employer")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("version", alone.getVersion(), "companyName", "Other Courier", "effectiveDay", "monday"))
                .exchange().expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("PHASE0_SELF_EMPLOYED");

        create(token, career.id(), ownDelivery("monday", "08:00:00", "11:00:00")).expectStatus().isCreated();
        hire(token, career.id(), "Other Courier").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_WEEK_OPEN");
        generatePayslip(token, career.id(), 2);
        var week = payslipRepository.findAllByCareerIdOrderByGeneratedAtDescIdDesc(career.id()).getFirst();
        assertThat(week.getGrossAmount()).isZero();
        assertThat(week.getDepositAmount()).isEqualByComparingTo("65.43");

        hire(token, career.id(), "Other Courier").expectStatus().isOk().expectBody()
                .jsonPath("$.selfEmployed").isEqualTo(false).jsonPath("$.companyName").isEqualTo("Other Courier");
        hire(token, career.id(), "Third Courier").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_ALREADY_EMPLOYED");
        restTestClient.get().uri(path(career.id(), "/events")).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$[0].changes.courierEmployment").isEqualTo("SELF_EMPLOYED")
                .jsonPath("$[0].changes.company.previous").isEqualTo("Road Logistics")
                .jsonPath("$[0].changes.settlement.amount").exists()
                .jsonPath("$[1].changes.courierEmployment").isEqualTo("HIRED");
    }

    @Test
    void selfEmployedCourierObtainsTheCdlAndStillBuysATruckLater() {
        String token = accessToken(saveUser("own-car-cdl@example.com"));
        CareerResponse career = createCourier(token, "TX", "Dallas, TX", "90000.00");
        buy(token, career.id(), "CAR", "9000.00").expectStatus().isCreated();
        resign(token, career.id()).expectStatus().isOk();
        obtain(token, career.id(), "OWN_MONEY", "Lone Star Haul").expectStatus().isOk();
        CareerEntity trucker = career(career.id());
        assertThat(trucker.isSelfEmployed()).isFalse();
        assertThat(trucker.getCompanyName()).isEqualTo("Lone Star Haul");

        buy(token, career.id(), "CAR", "9000.00").expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE0_CAR_UNAVAILABLE");
        buy(token, career.id(), "TRUCK", "50000.00").expectStatus().isCreated().expectBody()
                .jsonPath("$.vehicleKind").isEqualTo("TRUCK").jsonPath("$.currentPhase").isEqualTo(2);
    }

    @Test
    void hidesTheCareerFromOthersAndDocumentsTheEndpoint() {
        String token = accessToken(saveUser("cdl-owner@example.com"));
        String intruder = accessToken(saveUser("cdl-intruder@example.com"));
        CareerResponse career = createCourier(token, "TX", "Dallas, TX", "100.00");
        restTestClient.get().uri(path(career.id(), "/cdl")).headers(headers -> headers.setBearerAuth(intruder))
                .exchange().expectStatus().isNotFound();
        obtain(intruder, career.id(), "OWN_MONEY", "Pacific Haul").expectStatus().isNotFound();
        resign(intruder, career.id()).expectStatus().isNotFound();
        hire(intruder, career.id(), "Pacific Haul").expectStatus().isNotFound();
        restTestClient.get().uri(path(career.id(), "/cdl")).exchange().expectStatus().isUnauthorized();
        restTestClient.get().uri("/v3/api-docs").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.paths['/api/v1/careers/{careerId}/cdl'].post.responses['409']").exists();
    }

    private CdlOperations.Status status(String token, UUID careerId) {
        return Objects.requireNonNull(restTestClient.get().uri(path(careerId, "/cdl"))
                .headers(headers -> headers.setBearerAuth(token)).exchange().expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectBody(CdlOperations.Status.class).returnResult().getResponseBody());
    }

    private RestTestClient.ResponseSpec obtain(String token, UUID careerId, String funding, String carrierName) {
        CareerEntity career = career(careerId);
        return restTestClient.post().uri(path(careerId, "/cdl")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("funding", funding, "carrierName", carrierName, "effectiveDay", "MONDAY",
                        "expectedOperationalWeek", career.getCurrentOperationalWeek(), "expectedBalance", career.getBalance()))
                .exchange();
    }

    private RestTestClient.ResponseSpec resign(String token, UUID careerId) {
        return restTestClient.post().uri(path(careerId, "/courier-employment/resignation"))
                .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("effectiveDay", "MONDAY", "expectedOperationalWeek", career(careerId).getCurrentOperationalWeek()))
                .exchange();
    }

    private RestTestClient.ResponseSpec hire(String token, UUID careerId, String companyName) {
        return restTestClient.post().uri(path(careerId, "/courier-employment/hiring"))
                .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("companyName", companyName, "effectiveDay", "MONDAY",
                        "expectedOperationalWeek", career(careerId).getCurrentOperationalWeek()))
                .exchange();
    }

    private RestTestClient.ResponseSpec buy(String token, UUID careerId, String kind, String price) {
        CareerEntity career = career(careerId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("operationId", UUID.randomUUID()); body.put("vehicleKind", kind); body.put("acquisitionType", "CASH");
        body.put("vehicleCondition", "USED"); body.put("make", "Ford"); body.put("model", "F-150");
        body.put("initialOdometer", 0); body.put("purchasePrice", new BigDecimal(price));
        body.put("expectedOperationalWeek", career.getCurrentOperationalWeek()); body.put("expectedBalance", career.getBalance());
        return restTestClient.post().uri(path(careerId, "/vehicles/acquisitions"))
                .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON).body(body).exchange();
    }

    private Map<String, Object> ownDelivery(String day, String departure, String arrival) {
        Map<String, Object> body = deliveryBody(day, 5);
        body.put("departureTime", departure); body.put("arrivalTime", arrival);
        body.put("officialDistance", 120); body.put("ownAccount", true);
        return body;
    }

    private TripResponse deliver(String token, UUID careerId, String day, int rating) {
        return Objects.requireNonNull(create(token, careerId, deliveryBody(day, rating)).expectStatus().isCreated()
                .expectBody(TripResponse.class).returnResult().getResponseBody());
    }

    private RestTestClient.ResponseSpec create(String token, UUID careerId, Map<String, Object> body) {
        return restTestClient.post().uri(path(careerId, "/trips")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange();
    }

    private Map<String, Object> deliveryBody(String day, int rating) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("departureDay", day); body.put("departureTime", "08:00:00");
        body.put("arrivalDay", day); body.put("arrivalTime", "11:00:00");
        body.put("originCity", "Dallas, TX"); body.put("destinationCity", "Austin, TX");
        body.put("type", "LOADED"); body.put("officialDistance", 196);
        body.put("courierCargo", "DOCUMENTS"); body.put("customerRating", rating);
        return body;
    }

    private void generatePayslip(String token, UUID careerId, int week) {
        restTestClient.post().uri(path(careerId, "/payslips")).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("expectedOperationalWeek", week))
                .exchange().expectStatus().isCreated();
    }

    private CareerEntity career(UUID careerId) { return careerRepository.findById(careerId).orElseThrow(); }

    private String path(UUID careerId, String resource) { return CAREERS_PATH + "/" + careerId + resource + "?game=ATS"; }

    private CareerResponse createCourier(String token, String stateCode, String baseCity, String balance) {
        return Objects.requireNonNull(createCareer(token, "ATS", stateCode, baseCity, balance, 0).expectStatus().isCreated()
                .expectBody(CareerResponse.class).returnResult().getResponseBody());
    }

    private RestTestClient.ResponseSpec createCareer(String token, String game, String stateCode, String baseCity,
                                                     String balance, int startingPhase) {
        boolean ats = "ATS".equals(game);
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("game", game); request.put("driverName", "Courier Driver"); request.put("companyName", "Road Logistics");
        request.put("initialBalance", new BigDecimal(balance));
        request.put("baseCurrency", ats ? "USD" : "EUR"); request.put("displayCurrency", ats ? "USD" : "EUR");
        request.put("exchangeRate", new BigDecimal("1.00000000")); request.put("exchangeRateAsOf", "2026-08-26");
        if (ats) request.put("stateCode", stateCode); else request.put("countryCode", "DE");
        request.put("baseCity", baseCity);
        request.put("defaultTruckMake", "Ford"); request.put("defaultTruckModel", "Bronco");
        request.put("startingPhase", startingPhase);
        return restTestClient.post().uri(CAREERS_PATH).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(request).exchange();
    }

    private UserEntity saveUser(String email) {
        Instant now = Instant.now().minus(1, ChronoUnit.MINUTES);
        return userRepository.saveAndFlush(new UserEntity(UUID.randomUUID(), email, email.toLowerCase(),
                "encoded-password-not-used-by-this-test", "Courier Owner", UserStatus.ACTIVE, UserRole.USER,
                true, now, now, now, null));
    }

    private String accessToken(UserEntity user) { return accessTokenIssuer.issue(user, UUID.randomUUID()).token(); }
}
