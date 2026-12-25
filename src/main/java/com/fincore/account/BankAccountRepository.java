package com.fincore.account;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for the `BANK_ACCOUNTS` Oracle table.
 *
 * <p><strong>Previous Flow:</strong> Called by `AccountServiceImpl` (CRUD, ownership lookups, and
 * sequence generation) and by `BeneficiaryServiceImpl.addBeneficiary(...)` (to verify an internal
 * FinCore destination account exists, is not closed, and does not belong to the same customer).
 *
 * <p><strong>Current Responsibility:</strong> Encapsulates account queries—including the
 * ownership-scoped lookup `findByAccountIdAndCustomerId` used to prevent IDOR access—and exposes
 * a native query against Oracle sequence `FINCORE_ACCOUNT_NO_SEQ`.
 *
 * <p><strong>Next Flow:</strong> Executes SQL against `BANK_ACCOUNTS` and `FINCORE_ACCOUNT_NO_SEQ`
 * in Oracle.
 */
public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

    List<BankAccount> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    /** Ownership-scoped lookup combining accountId and customerId to prevent IDOR cross-user access. */
    Optional<BankAccount> findByAccountIdAndCustomerId(Long accountId, Long customerId);

    /** Looks up an account by its unique 12-digit number (used by `BeneficiaryServiceImpl` for internal payee checks). */
    Optional<BankAccount> findByAccountNumber(String accountNumber);

    // Native Oracle sequence call generating collision-free 12-digit account numbers (starts at 100100000001).
    @Query(value = "SELECT FINCORE_ACCOUNT_NO_SEQ.NEXTVAL FROM DUAL", nativeQuery = true)
    Long nextAccountNumberSequence();
}
