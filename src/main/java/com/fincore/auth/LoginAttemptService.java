
package com.fincore.auth;

import com.fincore.customer.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Service managing failed-login counters and temporary account lockouts in isolated transactions.
 *
 * <p><b>Previous Flow:</b> Called by {@code AuthService.authenticate(...)} (and
 * {@code resetAttempts} from {@code AuthService.authenticateWithOtp(...)}) and mocked in
 * {@code AuthServiceTest}.</p>
 *
 * <p><b>Current Responsibility:</b> Delegates atomic SQL updates to {@code CustomerRepository}
 * using {@code Propagation.REQUIRES_NEW}. Running in a separate transaction guarantees that a failed
 * login increment or 15-minute lockout commits even when {@code AuthService} immediately throws
 * {@link InvalidCredentialsException} and rolls back its own transaction.</p>
 *
 * <p><b>Next Flow:</b> Executes native SQL {@code UPDATE} statements against the {@code customers}
 * table via {@code CustomerRepository} (which locks the account for {@value #LOCK_MINUTES} minutes
 * once failed attempts reach 5).</p>
 */
@Service
public class LoginAttemptService {

    /** Duration a customer account stays locked after reaching the failed-login threshold. */
    private static final int LOCK_MINUTES = 15;

    private final CustomerRepository customerRepository;

    public LoginAttemptService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    /** Atomically increments failed attempts and sets {@code locked_until} if the threshold (5) is hit. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long customerId) {
        LocalDateTime now = LocalDateTime.now();

        customerRepository.recordFailedLogin(
                customerId,
                now,
                now.plusMinutes(LOCK_MINUTES)
        );
    }

    /** Clears failed-login count and any lockout timestamp after a successful password or OTP login. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void resetAttempts(Long customerId) {
        customerRepository.resetFailedLogins(customerId);
    }

    /** Clears a lockout timestamp only after it has expired ({@code locked_until <= now}). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void clearExpiredLock(Long customerId) {
        customerRepository.clearExpiredLock(
                customerId,
                LocalDateTime.now()
        );
    }
}
