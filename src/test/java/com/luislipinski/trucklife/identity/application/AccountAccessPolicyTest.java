package com.luislipinski.trucklife.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.luislipinski.trucklife.identity.config.IdentityProperties;
import com.luislipinski.trucklife.identity.domain.UserRole;
import com.luislipinski.trucklife.identity.domain.UserStatus;
import com.luislipinski.trucklife.identity.persistence.UserEntity;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

public class AccountAccessPolicyTest {

    private static final Instant NOW = Instant.parse("2026-08-24T12:00:00Z");

    @Test
    void blocksUnverifiedAccountsWhileVerificationIsRequired() {
        AccountAccessPolicy policy = policy(true);

        assertThat(policy.emailVerificationRequired()).isTrue();
        assertThat(policy.isBlockedByEmailVerification(user(UserStatus.PENDING_VERIFICATION, false))).isTrue();
        assertThat(policy.canHoldSession(user(UserStatus.PENDING_VERIFICATION, false))).isFalse();
        assertThat(policy.canHoldSession(user(UserStatus.ACTIVE, false))).isFalse();
        assertThat(policy.canHoldSession(user(UserStatus.ACTIVE, true))).isTrue();
    }

    @Test
    void allowsUnverifiedAccountsWhenVerificationIsOptional() {
        AccountAccessPolicy policy = policy(false);

        assertThat(policy.emailVerificationRequired()).isFalse();
        assertThat(policy.isBlockedByEmailVerification(user(UserStatus.PENDING_VERIFICATION, false))).isFalse();
        assertThat(policy.canHoldSession(user(UserStatus.PENDING_VERIFICATION, false))).isTrue();
        assertThat(policy.canHoldSession(user(UserStatus.ACTIVE, true))).isTrue();
    }

    @Test
    void neverAllowsLockedOrDisabledAccounts() {
        for (UserStatus status : List.of(UserStatus.LOCKED, UserStatus.DISABLED)) {
            assertThat(policy(true).canHoldSession(user(status, true))).isFalse();
            assertThat(policy(false).canHoldSession(user(status, true))).isFalse();
            assertThat(policy(false).canHoldSession(user(status, false))).isFalse();
        }
    }

    public static AccountAccessPolicy policy(boolean emailVerificationRequired) {
        IdentityProperties.Policy limit = new IdentityProperties.Policy(5, Duration.ofMinutes(1));
        return new AccountAccessPolicy(new IdentityProperties(
                Duration.ofHours(24),
                emailVerificationRequired,
                new IdentityProperties.RateLimits(limit, limit, limit, limit, limit)
        ));
    }

    private UserEntity user(UserStatus status, boolean emailVerified) {
        return new UserEntity(
                UUID.randomUUID(),
                "driver@example.com",
                "driver@example.com",
                "encoded-password",
                "Road Driver",
                status,
                UserRole.USER,
                emailVerified,
                emailVerified ? NOW : null,
                NOW,
                NOW,
                null
        );
    }
}
