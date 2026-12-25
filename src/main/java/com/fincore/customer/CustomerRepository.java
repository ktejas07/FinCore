
package com.fincore.customer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Customer} queries and atomic lockout updates.
 *
 * <p><b>Previous Flow:</b> Called by {@code CustomerService}, {@code AuthService},
 * {@code LoginAttemptService}, {@code OtpService}, {@code NotificationService},
 * and {@code AccountServiceImpl}.
 *
 * <p><b>Current Responsibility:</b> Provides standard uniqueness/lookup methods
 * (case-insensitive email, mobile, PAN, Aadhaar hash) plus three native SQL
 * {@code @Modifying} updates for brute-force login lockout. Native SQL with
 * {@code CASE} expressions executes atomically in a single DB statement, avoiding
 * race conditions when parallel failed logins hit the same account simultaneously.
 *
 * <p><b>Next Flow:</b> Executes SQL against the Oracle {@code CUSTOMERS} table
 * (see unique indexes {@code UK_CUSTOMERS_MOBILE}, {@code UK_CUSTOMERS_PAN},
 * {@code UK_CUSTOMERS_AADHAAR}).
 */
public interface CustomerRepository
        extends JpaRepository<Customer, Long> {

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByMobileNumber(String mobileNumber);

    boolean existsByPanNumber(String panNumber);

    boolean existsByAadhaarHash(String aadhaarHash);

    Optional<Customer> findByEmailIgnoreCase(String email);

    Optional<Customer> findByMobileNumber(String mobileNumber);

    // Atomically increments failed_login_attempts and sets locked_until on the 5th failure.
    // Using SQL CASE in one UPDATE prevents concurrent login requests from losing counts;
    // if a previous lock has already expired (locked_until <= :now), it restarts cleanly at 1.
    @Modifying
    @Query(value = """
        UPDATE customers
        SET failed_login_attempts =
                CASE
                    WHEN locked_until IS NOT NULL
                         AND locked_until <= :now
                    THEN 1
                    ELSE failed_login_attempts + 1
                END,
            locked_until =
                CASE
                    WHEN locked_until IS NOT NULL
                         AND locked_until <= :now
                    THEN NULL
                    WHEN failed_login_attempts + 1 >= 5
                    THEN :lockUntil
                    ELSE locked_until
                END
        WHERE customer_id = :customerId
        """, nativeQuery = true)
    int recordFailedLogin(
            @Param("customerId") Long customerId,
            @Param("now") LocalDateTime now,
            @Param("lockUntil") LocalDateTime lockUntil);

    // Clears failure counter and lock timestamp after a successful login
    @Modifying
    @Query(value = """
        UPDATE customers
        SET failed_login_attempts = 0,
            locked_until = NULL
        WHERE customer_id = :customerId
        """, nativeQuery = true)
    int resetFailedLogins(
            @Param("customerId") Long customerId);

    // Resets counter/lock only if the lockout window has already expired (no-op if still locked)
    @Modifying
    @Query(value = """
        UPDATE customers
        SET failed_login_attempts = 0,
            locked_until = NULL
        WHERE customer_id = :customerId
          AND locked_until IS NOT NULL
          AND locked_until <= :now
        """, nativeQuery = true)
    int clearExpiredLock(
            @Param("customerId") Long customerId,
            @Param("now") LocalDateTime now);
}
