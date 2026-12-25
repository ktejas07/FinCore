package com.fincore.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for the {@code NOTIFICATIONS} table.
 *
 * <p><b>Previous Flow:</b> Injected into and called by {@link NotificationService}.
 *
 * <p><b>Current Responsibility:</b> Combines derived query methods (inbox lists, ownership-scoped
 * lookup, unread/status counts) with a bulk JPQL {@code @Modifying} update for mark-all-read so
 * updating dozens of rows takes one SQL statement instead of one UPDATE per row.
 *
 * <p><b>Next Flow:</b> Executes SQL against the {@code NOTIFICATIONS} database table.
 */
public interface NotificationRecordRepository extends JpaRepository<NotificationRecord, Long> {

    List<NotificationRecord> findTop50ByCustomerIdOrderByCreatedAtDesc(Long customerId);

    List<NotificationRecord> findTop50ByCustomerIdAndChannelOrderByCreatedAtDesc(Long customerId, String channel);

    Optional<NotificationRecord> findByNotificationIdAndCustomerId(Long notificationId, Long customerId);

    long countByCustomerIdAndRead(Long customerId, Integer read);

    long countByCustomerIdAndStatus(Long customerId, String status);

    // Bulk-marks all unread notifications for a customer as read in a single SQL UPDATE.
    @Modifying
    @Query("UPDATE NotificationRecord n SET n.read = 1, n.readAt = :now WHERE n.customerId = :customerId AND n.read = 0")
    int markAllRead(@Param("customerId") Long customerId, @Param("now") LocalDateTime now);
}
