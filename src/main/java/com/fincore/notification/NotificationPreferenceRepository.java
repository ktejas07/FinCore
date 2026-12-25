package com.fincore.notification;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for the {@code NOTIFICATION_PREFERENCES} table.
 *
 * <p><b>Previous Flow:</b> Injected into and called by {@link NotificationService}.
 *
 * <p><b>Current Responsibility:</b> Inherits standard CRUD operations keyed by {@code customerId}
 * ({@code Long}), requiring no custom queries because each customer has at most one preference row.
 *
 * <p><b>Next Flow:</b> Reads and writes rows in the {@code NOTIFICATION_PREFERENCES} database table.
 */
public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, Long> {
}
