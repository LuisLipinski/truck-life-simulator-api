package com.luislipinski.trucklife.identity.application;

import com.luislipinski.trucklife.identity.config.IdentityProperties;
import com.luislipinski.trucklife.identity.domain.UserStatus;
import com.luislipinski.trucklife.identity.persistence.UserEntity;
import org.springframework.stereotype.Component;

/**
 * Single place that decides whether an account may hold a session.
 *
 * <p>When {@code identity.email-verification-required} is {@code false}, accounts that never
 * confirmed their e-mail can sign in. Nothing is marked as verified in the database, so turning
 * the requirement back on restores the original behavior for those accounts.</p>
 */
@Component
public class AccountAccessPolicy {

    private final boolean emailVerificationRequired;

    public AccountAccessPolicy(IdentityProperties properties) {
        this.emailVerificationRequired = properties.emailVerificationRequired();
    }

    public boolean emailVerificationRequired() {
        return emailVerificationRequired;
    }

    public boolean isBlockedByEmailVerification(UserEntity user) {
        return emailVerificationRequired
                && (user.getStatus() == UserStatus.PENDING_VERIFICATION || !user.isEmailVerified());
    }

    public boolean canHoldSession(UserEntity user) {
        if (isBlockedByEmailVerification(user)) {
            return false;
        }
        return user.getStatus() == UserStatus.ACTIVE
                || user.getStatus() == UserStatus.PENDING_VERIFICATION;
    }
}
