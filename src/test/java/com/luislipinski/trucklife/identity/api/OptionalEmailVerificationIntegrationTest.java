package com.luislipinski.trucklife.identity.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.luislipinski.trucklife.identity.domain.UserStatus;
import com.luislipinski.trucklife.identity.email.VerificationEmailDeliveryPort;
import com.luislipinski.trucklife.identity.persistence.RefreshTokenRepository;
import com.luislipinski.trucklife.identity.persistence.UserActionTokenRepository;
import com.luislipinski.trucklife.identity.persistence.UserEntity;
import com.luislipinski.trucklife.identity.persistence.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "identity.email-verification-required=false"
)
@AutoConfigureRestTestClient
@ActiveProfiles("test")
@Testcontainers
class OptionalEmailVerificationIntegrationTest {

    private static final String EMAIL = "unverified@example.com";
    private static final String PASSWORD = "a valid session password";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgres:18-alpine")
    );

    @Autowired
    private RestTestClient restTestClient;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UserActionTokenRepository actionTokenRepository;

    @MockitoBean
    private VerificationEmailDeliveryPort emailDelivery;

    @BeforeEach
    void cleanPersistence() {
        refreshTokenRepository.deleteAllInBatch();
        actionTokenRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void letsANewAccountSignInAndUseProtectedEndpointsWithoutConfirmingTheEmail() {
        register();

        AccessTokenResponse session = restTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", EMAIL, "password", PASSWORD))
                .exchange()
                .expectStatus().isOk()
                .expectBody(AccessTokenResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(session).isNotNull();
        restTestClient.get()
                .uri("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.email").isEqualTo(EMAIL)
                .jsonPath("$.emailVerified").isEqualTo(false);
        verify(emailDelivery, never()).sendVerificationEmail(anyString(), anyString(), anyString(), any());
    }

    @Test
    void keepsTheAccountUnverifiedSoTheRequirementCanBeRestored() {
        register();

        UserEntity user = userRepository.findByNormalizedEmail(EMAIL).orElseThrow();

        assertThat(user.isEmailVerified()).isFalse();
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
    }

    @Test
    void letsAnUnverifiedAccountRequestAPasswordReset() {
        register();

        restTestClient.post()
                .uri("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", EMAIL))
                .exchange()
                .expectStatus().isAccepted();

        verify(emailDelivery).sendPasswordResetEmail(eq(EMAIL), eq("Road Driver"), anyString(), any());
    }

    private void register() {
        restTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", EMAIL, "displayName", "Road Driver", "password", PASSWORD))
                .exchange()
                .expectStatus().isAccepted();
    }
}
