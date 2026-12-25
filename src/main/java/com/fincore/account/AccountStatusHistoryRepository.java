package com.fincore.account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for querying and saving `AccountStatusHistory` audit rows.
 *
 * <p><strong>Previous Flow:</strong> Called by `AccountServiceImpl` (`recordStatusChange` and
 * `getAccountHistory`).
 *
 * <p><strong>Current Responsibility:</strong> Provides CRUD operations via `JpaRepository` plus
 * a derived query returning an account's history ordered newest-first (`CHANGED_AT DESC`).
 *
 * <p><strong>Next Flow:</strong> Executes SQL against the Oracle `ACCOUNT_STATUS_HISTORY` table.
 */
public interface AccountStatusHistoryRepository extends JpaRepository<AccountStatusHistory, Long> {
    List<AccountStatusHistory> findByAccountIdOrderByChangedAtDesc(Long accountId);
}
