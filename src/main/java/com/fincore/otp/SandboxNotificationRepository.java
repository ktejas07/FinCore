package com.fincore.otp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for the {@code SANDBOX_NOTIFICATIONS} table.
 *
 * <p><b>Previous Flow:</b> Called by {@code SandboxNotificationProvider} to persist simulated
 * messages and by {@link OtpService} to read inbox entries (or save fallback entries in tests).
 *
 * <p><b>Current Responsibility:</b> Provides standard JPA CRUD plus a derived top-10 newest-first
 * query scoped by {@code customerId} so the sandbox inbox stays bounded and fast.
 *
 * <p><b>Next Flow:</b> Queries and writes rows in the {@code SANDBOX_NOTIFICATIONS} table.
 */
public interface SandboxNotificationRepository extends JpaRepository<SandboxNotification, Long> {
    // Returns the 10 most recent sandbox messages for a customer, newest first.
    List<SandboxNotification> findTop10ByCustomerIdOrderByCreatedAtDesc(Long customerId);
}
