
package com.fincore.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for {@link LoginAuditLog} entries.
 *
 * <p><b>Previous Flow:</b> Injected into and called by {@code LoginAuditService.recordLoginAttempt(...)}
 * (and verified directly in {@code LoginAuditServiceTest}).</p>
 *
 * <p><b>Current Responsibility:</b> Inherits standard CRUD operations (such as {@code save(...)}
 * and {@code count()}) from {@code JpaRepository<LoginAuditLog, Long>} without writing SQL.</p>
 *
 * <p><b>Next Flow:</b> Executes SQL statements against the {@code LOGIN_AUDIT_LOGS} table via Hibernate.</p>
 */
@Repository
public interface LoginAuditRepository
        extends JpaRepository<LoginAuditLog, Long> {
}
