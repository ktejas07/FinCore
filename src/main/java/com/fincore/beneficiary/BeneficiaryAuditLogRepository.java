package com.fincore.beneficiary;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for {@link BeneficiaryAuditLog}.
 *
 * <p><b>Previous Flow:</b> Called by {@code BeneficiaryServiceImpl#recordAudit}
 * (using inherited {@code save}) and {@code BeneficiaryServiceImpl#getBeneficiaryHistory}.
 *
 * <p><b>Current Responsibility:</b> Provides database access to the
 * {@code BENEFICIARY_AUDIT_LOGS} table without writing manual SQL. Spring Data
 * automatically generates the query from the derived method name.
 *
 * <p><b>Next Flow:</b> Queries the Oracle {@code BENEFICIARY_AUDIT_LOGS} table
 * (indexed on {@code BENEFICIARY_ID, PERFORMED_AT DESC}) and returns entries
 * ordered newest-first for {@code GET /api/beneficiaries/{beneficiaryId}/history}.
 */
public interface BeneficiaryAuditLogRepository extends JpaRepository<BeneficiaryAuditLog, Long> {
    // Returns newest audit entries first using IDX_BENEF_AUDIT_BENEF_ID
    List<BeneficiaryAuditLog> findByBeneficiaryIdOrderByPerformedAtDesc(Long beneficiaryId);
}
