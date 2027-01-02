package com.luislipinski.trucklife.payroll.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.luislipinski.trucklife.career.api.CareerResponse;
import com.luislipinski.trucklife.career.domain.CareerGame;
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
import com.luislipinski.trucklife.payroll.persistence.PayslipEntity;
import com.luislipinski.trucklife.payroll.persistence.PayslipLineRepository;
import com.luislipinski.trucklife.payroll.persistence.PayslipRepository;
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
class EmploymentSettlementApiIntegrationTest {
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
    void changingCompanyPaysWhatTheOldOneOwesOnlyOnce() {
        String token = accessToken(saveUser("settlement-ca@example.com"));
        CareerResponse career = createCareer(token, "CA", "Los Angeles, CA");
        assertThat(quote(token, career.id()).amount()).isEqualByComparingTo("0.00");
        generatePayslip(token, career.id(), 1);

        EmploymentSettlementResponse quote = quote(token, career.id());
        assertThat(quote.companyName()).isEqualTo("Road Logistics");
        assertThat(quote.currency()).isEqualTo("USD");
        assertThat(quote.amount()).isPositive();
        assertThat(quote.items()).singleElement().satisfies(item -> {
            assertThat(item.code().name()).isEqualTo("UNUSED_LEAVE");
            assertThat(item.grossAmount()).isGreaterThan(item.amount());
        });

        BigDecimal before = career(career.id()).getBalance();
        changeEmployer(token, career.id(), "New Logistics");

        CareerEntity changed = career(career.id());
        assertThat(changed.getCompanyName()).isEqualTo("New Logistics");
        assertThat(changed.getBalance()).isEqualByComparingTo(before.add(quote.amount()));
        List<LedgerEntryEntity> ledger = ledgerRepository
                .findAllByCareerIdOrderByRecordedAtDescEntryOrderDescIdDesc(career.id(), Pageable.ofSize(1));
        assertThat(ledger.getFirst().getDescription()).isEqualTo("Rescisão da Road Logistics");
        assertThat(ledger.getFirst().getBalanceDelta()).isEqualByComparingTo(quote.amount());
        restTestClient.get().uri(CAREERS_PATH + "/" + career.id() + "/events?game=ATS")
                .headers(headers -> headers.setBearerAuth(token)).exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].changes.company.next").isEqualTo("New Logistics")
                .jsonPath("$[0].changes.settlement.currency").isEqualTo("USD")
                .jsonPath("$[0].changes.settlement.items[0].code").isEqualTo("UNUSED_LEAVE");

        assertThat(quote(token, career.id()).amount()).isEqualByComparingTo("0.00");
        changeEmployer(token, career.id(), "Third Logistics");
        assertThat(career(career.id()).getBalance()).isEqualByComparingTo(changed.getBalance());

        generatePayslip(token, career.id(), 2);
        assertThat(quote(token, career.id()).amount()).isPositive();
    }

    @Test
    void statesThatLeaveVacationToTheCompanyOnlyChangeTheEmployer() {
        String token = accessToken(saveUser("settlement-az@example.com"));
        CareerResponse career = createCareer(token, "AZ", "Phoenix, AZ");
        generatePayslip(token, career.id(), 1);
        BigDecimal before = career(career.id()).getBalance();

        EmploymentSettlementResponse quote = quote(token, career.id());
        assertThat(quote.amount()).isEqualByComparingTo("0.00");
        assertThat(quote.items()).isEmpty();
        assertThat(quote.policySummary()).contains("Neste estado");
        changeEmployer(token, career.id(), "New Logistics");

        assertThat(career(career.id()).getBalance()).isEqualByComparingTo(before);
        restTestClient.get().uri(CAREERS_PATH + "/" + career.id() + "/events?game=ATS")
                .headers(headers -> headers.setBearerAuth(token)).exchange().expectStatus().isOk().expectBody()
                .jsonPath("$[0].changes.settlement").doesNotExist();
    }

    @Test
    void importedPayslipsAlreadySettledOrFromAnotherCompanyAreNotPaidAgain() {
        String token = accessToken(saveUser("settlement-import@example.com"));
        CareerResponse career = createCareer(token, "CA", "Los Angeles, CA");
        importPayslip(career.id(), 1, "{\"imported\":true,\"legacySnapshot\":{\"employer\":\"Old Haul\"}}");
        importPayslip(career.id(), 2, "{\"imported\":true,\"legacySnapshot\":{\"employer\":\"Road Logistics\",\"exitSettled\":true}}");
        assertThat(quote(token, career.id()).amount()).isEqualByComparingTo("0.00");

        importPayslip(career.id(), 3, "{\"imported\":true,\"legacySnapshot\":{\"employer\":\"Road Logistics\"}}");
        assertThat(quote(token, career.id()).amount()).isEqualByComparingTo("50.00");
    }

    @Test
    void driverWithAnOwnedTruckHasNoEmployerToLeave() {
        String token = accessToken(saveUser("settlement-phase2@example.com"));
        CareerResponse career = createCareer(token, "CA", "Los Angeles, CA");
        CareerEntity persisted = career(career.id());
        persisted.unlockPhase2(Instant.now());
        careerRepository.saveAndFlush(persisted);

        restTestClient.get().uri(settlementPath(career.id())).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE1_EMPLOYMENT_ENDED");
        restTestClient.patch().uri(CAREERS_PATH + "/" + career.id() + "/employer?game=ATS")
                .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("version", career(career.id()).getVersion(), "companyName", "New Logistics", "effectiveDay", "monday"))
                .exchange().expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.code").isEqualTo("PHASE1_EMPLOYMENT_ENDED");
        assertThat(career(career.id()).getCompanyName()).isEqualTo("Road Logistics");
    }

    @Test
    void hidesTheQuoteFromOthersAndDocumentsIt() {
        String ownerToken = accessToken(saveUser("settlement-owner@example.com"));
        String intruderToken = accessToken(saveUser("settlement-intruder@example.com"));
        CareerResponse career = createCareer(ownerToken, "CA", "Los Angeles, CA");

        restTestClient.get().uri(settlementPath(career.id())).headers(headers -> headers.setBearerAuth(intruderToken))
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CAREER_NOT_FOUND");
        restTestClient.get().uri(settlementPath(career.id())).exchange().expectStatus().isUnauthorized();
        restTestClient.get().uri("/v3/api-docs").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.paths['/api/v1/careers/{careerId}/employment-settlement'].get.responses['200']").exists();
    }

    private EmploymentSettlementResponse quote(String token, UUID careerId) {
        return Objects.requireNonNull(restTestClient.get().uri(settlementPath(careerId))
                .headers(headers -> headers.setBearerAuth(token)).exchange().expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectBody(EmploymentSettlementResponse.class).returnResult().getResponseBody());
    }

    private void changeEmployer(String token, UUID careerId, String companyName) {
        restTestClient.patch().uri(CAREERS_PATH + "/" + careerId + "/employer?game=ATS")
                .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("version", career(careerId).getVersion(), "companyName", companyName, "effectiveDay", "monday"))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.companyName").isEqualTo(companyName);
    }

    private void generatePayslip(String token, UUID careerId, int week) {
        restTestClient.post().uri(CAREERS_PATH + "/" + careerId + "/payslips?game=ATS")
                .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expectedOperationalWeek", week)).exchange().expectStatus().isCreated();
    }

    private void importPayslip(UUID careerId, int week, String contextSnapshot) {
        BigDecimal gross = new BigDecimal("1300.00");
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        payslipRepository.saveAndFlush(new PayslipEntity(UUID.randomUUID(), careerId, CareerGame.ATS, week, null, week, week,
                (short) 1, "USD", gross, zero, zero, zero, gross, zero, gross, zero, zero, gross, zero, 0, 0, 0, 0,
                contextSnapshot, Instant.now()));
    }

    private CareerEntity career(UUID careerId) {
        return careerRepository.findById(careerId).orElseThrow();
    }

    private String settlementPath(UUID careerId) {
        return CAREERS_PATH + "/" + careerId + "/employment-settlement?game=ATS";
    }

    private CareerResponse createCareer(String token, String stateCode, String baseCity) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("game", CareerGame.ATS); request.put("driverName", "Settlement Driver"); request.put("companyName", "Road Logistics");
        request.put("initialBalance", new BigDecimal("5000.00"));
        request.put("baseCurrency", "USD"); request.put("displayCurrency", "USD");
        request.put("exchangeRate", new BigDecimal("1.00000000")); request.put("exchangeRateAsOf", "2026-08-26");
        request.put("stateCode", stateCode); request.put("baseCity", baseCity);
        request.put("cityMarketVersion", "test-v1"); request.put("cityMarketLabel", "Test market");
        request.put("cityCostFactor", new BigDecimal("1.0000")); request.put("citySalaryFactor", new BigDecimal("1.0000"));
        return Objects.requireNonNull(restTestClient.post().uri(CAREERS_PATH).headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(request).exchange().expectStatus().isCreated()
                .expectBody(CareerResponse.class).returnResult().getResponseBody());
    }

    private UserEntity saveUser(String email) {
        Instant now = Instant.now().minus(1, ChronoUnit.MINUTES);
        return userRepository.saveAndFlush(new UserEntity(UUID.randomUUID(), email, email.toLowerCase(),
                "encoded-password-not-used-by-this-test", "Settlement Owner", UserStatus.ACTIVE, UserRole.USER,
                true, now, now, now, null));
    }

    private String accessToken(UserEntity user) { return accessTokenIssuer.issue(user, UUID.randomUUID()).token(); }
}
