package com.fincore.beneficiary;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Beneficiary} persistence and queries.
 *
 * <p><b>Previous Flow:</b> Called by {@code BeneficiaryServiceImpl} for listing,
 * ownership-scoped lookups, duplicate checks, saving, and audit history lookup.
 *
 * <p><b>Current Responsibility:</b> Encapsulates derived JPA queries that accept
 * an {@code excludedStatus} parameter (passed as {@code "DELETED"}) so soft-deleted
 * rows stay hidden from normal reads and duplicate checks while remaining in the
 * database for audit compliance.
 *
 * <p><b>Next Flow:</b> Executes SQL against the Oracle {@code BENEFICIARIES} table,
 * backed by {@code IDX_BENEF_CUST_STATUS} and the function-based unique index
 * {@code UK_BENEF_CUST_ACCT_ACTIVE}.
 */
public interface BeneficiaryRepository extends JpaRepository<Beneficiary, Long> {

    // Lists all non-deleted payees for a customer, newest first
    List<Beneficiary> findByCustomerIdAndStatusNotOrderByCreatedAtDesc(Long customerId, String excludedStatus);

    // Ownership-scoped lookup that also excludes soft-deleted payees
    Optional<Beneficiary> findByBeneficiaryIdAndCustomerIdAndStatusNot(
            Long beneficiaryId, Long customerId, String excludedStatus);

    // Pre-checks duplicates among non-deleted rows (DB unique index is the final race-condition guard)
    boolean existsByCustomerIdAndAccountNumberAndIfscCodeAndStatusNot(
            Long customerId, String accountNumber, String ifscCode, String excludedStatus);
}
